package com.zergatul.cheatutils.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.CoreConfig;
import com.zergatul.cheatutils.configs.modules.McpServerConfig;
import com.zergatul.cheatutils.configs.modules.StatusOverlayConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.scripting.McpServer;
import com.zergatul.cheatutils.modules.scripting.StatusOverlay;
import com.zergatul.cheatutils.modules.utilities.Core;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.scripting.workspace.ScriptWorkspace;
import com.zergatul.cheatutils.web.WebServer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Drives the MCP server through its HTTP endpoint, like an MCP client does.
 * Requests are sent asynchronously while the test waits for ticks, because tools such as {@code exec_code}
 * and {@code take_screenshot} complete on the client thread.
 * Also covers the Window API input emulation, whose invokers target the 1.20.1 input handler signatures.
 */
public class McpServerGameTest implements ClientGameTest {

    private static final Set<String> TOOLS = Set.of(
            "list_script_types", "list_script_examples", "list_scripts", "get_script", "compile_script", "save_script",
            "get_last_attempted_script", "get_completions", "search_classes", "evaluate_expression", "exec_code",
            "take_screenshot");

    private final HttpClient client = HttpClient.newHttpClient();
    private ClientGameTestContext context;
    private URI endpoint;
    private int id;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<McpServerConfig> mcpSettings = McpServer.INSTANCE.getSettings();
        SettingHandle<CoreConfig> coreSettings = Core.INSTANCE.getSettings();
        SettingHandle<StatusOverlayConfig> overlaySettings = StatusOverlay.INSTANCE.getSettings();
        context.restoreAfterTest(mcpSettings);
        context.restoreAfterTest(coreSettings);
        String previousOverlay = overlaySettings.get().code();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            endpoint = context.computeOnClient(mc -> getEndpoint());
            diagnostics.record("endpoint", endpoint.toString());
            run(diagnostics, mcpSettings, coreSettings, overlaySettings);
        } finally {
            context.runOnClient(mc -> ScriptWorkspace.INSTANCE.save(new ScriptRef(ScriptType.OVERLAY), previousOverlay));
        }
    }

    private void run(
            GameTestDiagnostics diagnostics,
            SettingHandle<McpServerConfig> mcpSettings,
            SettingHandle<CoreConfig> coreSettings,
            SettingHandle<StatusOverlayConfig> overlaySettings
    ) {
        diagnostics.step("initialize", () -> {
            JsonObject params = new JsonObject();
            params.addProperty("protocolVersion", "2025-06-18");
            params.add("capabilities", new JsonObject());
            JsonObject info = new JsonObject();
            info.addProperty("name", "McpServerGameTest");
            info.addProperty("version", "1");
            params.add("clientInfo", info);
            JsonObject result = rpc("initialize", params);
            diagnostics.record("serverInfo", result.get("serverInfo"));
            check(result.has("protocolVersion") && result.has("capabilities") && result.has("serverInfo"), result.toString());
        });

        diagnostics.step("disabled server refuses tool calls", () -> {
            context.runOnClient(mc -> mcpSettings.set(McpServerConfig.defaults()));
            JsonObject result = callTool("evaluate_expression", object("expression", "1 + 2"));
            check(isError(result), result.toString());
        });

        context.runOnClient(mc -> mcpSettings.set(McpServerConfig.defaults()
                .withEnabled(true)
                .withAllowSavingScripts(true)
                .withAllowEvaluatingExpressions(true)
                .withAllowExecutingCode(true)
                .withAllowScreenshots(true)));

        diagnostics.step("tools are listed", () -> {
            Set<String> names = new HashSet<>();
            for (JsonElement tool : rpc("tools/list", new JsonObject()).getAsJsonArray("tools")) {
                names.add(tool.getAsJsonObject().get("name").getAsString());
            }
            check(names.equals(TOOLS), "tools " + names);
        });

        diagnostics.step("resources can be read", () -> {
            JsonArray resources = rpc("resources/list", new JsonObject()).getAsJsonArray("resources");
            check(resources.size() >= 3, resources.toString());
            for (JsonElement resource : resources) {
                String text = readResource(resource.getAsJsonObject().get("uri").getAsString());
                check(text.length() > 100, "short resource " + resource);
            }
            check(!readResource("cheatutils://docs/agents-guide").contains("HITBOX_SIZE"), "agents guide mentions Hitbox Size scripts");
            check(rpc("resources/templates/list", new JsonObject()).getAsJsonArray("resourceTemplates").size() >= 2, "resource templates");

            for (JsonElement item : structured(callTool("list_script_types", new JsonObject())).getAsJsonArray("items")) {
                JsonObject type = item.getAsJsonObject();
                if (type.has("documentation_uri")) {
                    check(!readResource(type.get("documentation_uri").getAsString()).isBlank(), "docs for " + type);
                }
            }
        });

        diagnostics.step("script examples compile", () -> {
            // examples use HTTP, packet events and Java interop
            CoreConfig previousCore = coreSettings.get();
            context.runOnClient(mc -> coreSettings.update(c -> c.withAdvancedScripting(true)));
            JsonArray items = structured(callTool("list_script_examples", new JsonObject())).getAsJsonArray("items");
            check(!items.isEmpty(), "no examples");
            List<String> failed = new ArrayList<>();
            for (JsonElement item : items) {
                String uri = item.getAsJsonObject().get("uri").getAsString();
                if (uri.endsWith("events-scripting/03-packets")) {
                    continue; // examples are shared between versions, this one uses Holder.getRegisteredName(), added in 1.20.5
                }
                String code = readResource(uri);
                String type = exampleType(uri);
                if (type == null) {
                    continue;
                }
                JsonObject result = structured(callTool("compile_script", object("type", type, "code", code)));
                if (!result.get("ok").getAsBoolean()) {
                    failed.add(uri + " " + result.get("diagnostics"));
                }
            }
            context.runOnClient(mc -> coreSettings.set(previousCore));
            diagnostics.record("examples", items.size());
            check(failed.isEmpty(), "examples don't compile: " + failed);
        });

        diagnostics.step("compile, complete and search", () -> {
            check(structured(callTool("compile_script", object("type", "KEYBINDING", "code", "ui.systemMessage(\"x\");"))).get("ok").getAsBoolean(), "valid script");
            JsonObject bad = structured(callTool("compile_script", object("type", "KEYBINDING", "code", "ui.noSuchMethod();")));
            check(!bad.get("ok").getAsBoolean() && !bad.getAsJsonArray("diagnostics").isEmpty(), bad.toString());
            JsonArray completions = structured(callTool("get_completions", object("type", "KEYBINDING", "code", "player.<cursor>"))).getAsJsonArray("items");
            check(!completions.isEmpty(), "no completions");
            JsonObject search = new JsonObject();
            search.addProperty("query", "Minecraft");
            search.addProperty("limit", 10);
            check(!structured(callTool("search_classes", search)).getAsJsonArray("items").isEmpty(), "no classes");
        });

        diagnostics.step("evaluate and execute", () -> {
            JsonObject value = structured(callTool("evaluate_expression", object("expression", "1 + 2")));
            check(value.get("ok").getAsBoolean() && value.get("value").getAsString().equals("3"), value.toString());
            JsonObject exec = structured(callTool("exec_code", object("code", "executionLog.write(\"hello\");")));
            check(exec.get("ok").getAsBoolean() && exec.getAsJsonArray("records").toString().equals("[\"hello\"]"), exec.toString());
            JsonObject failing = structured(callTool("exec_code", object("code", "int[] a = new int[0]; a[1] = 2;")));
            check(!failing.get("ok").getAsBoolean() && failing.has("error"), failing.toString());
        });

        diagnostics.step("window api emulates keyboard and mouse", () -> {
            context.runOnClient(mc -> mc.player.getInventory().selected = 0);
            // GLFW_KEY_3 selects the third hotbar slot
            exec("window.emulateKeyPressEvent(51, 0, 0, 1); window.emulateKeyPressEvent(51, 0, 0, 0);");
            context.waitFor(mc -> mc.player.getInventory().selected == 2, 20);

            // the first click may only grab the mouse
            exec("window.emulateMouseButtonEvent(0, 0, 1); window.emulateMouseButtonEvent(0, 0, 0); window.emulateMouseButtonEvent(0, 0, 1);");
            check(context.computeOnClient(mc -> mc.options.keyAttack.isDown()), "attack is not down");
            exec("window.emulateMouseButtonEvent(0, 0, 0);");
            check(context.computeOnClient(mc -> !mc.options.keyAttack.isDown()), "attack is still down");

            context.setScreen(() -> new ChatScreen(""));
            context.waitFor(mc -> mc.screen instanceof ChatScreen);
            exec("window.emulateCharTypedEvent(104); window.emulateCharTypedEvent(105);");
            String typed = context.computeOnClient(mc -> chatInput(mc).getValue());
            check(typed.equals("hi"), "typed " + typed);
            context.setScreen(() -> null);
        });

        diagnostics.step("screenshot", () -> {
            JsonObject result = callTool("take_screenshot", new JsonObject());
            JsonObject image = result.getAsJsonArray("content").get(0).getAsJsonObject();
            check(image.get("type").getAsString().equals("image"), result.toString());
            byte[] png = Base64.getDecoder().decode(image.get("data").getAsString());
            // PNG signature, then the IHDR chunk with big-endian width and height
            check(png.length > 24 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G', "not a PNG");
            ByteBuffer header = ByteBuffer.wrap(png, 16, 8);
            int[] size = new int[] { header.getInt(), header.getInt() };
            int[] window = context.computeOnClient(mc -> new int[] { mc.getMainRenderTarget().width, mc.getMainRenderTarget().height });
            diagnostics.record("screenshot", size[0] + "x" + size[1]);
            check(size[0] == window[0] && size[1] == window[1], "screenshot " + size[0] + "x" + size[1]);
        });

        diagnostics.step("read missing script", () -> {
            context.runOnClient(mc -> overlaySettings.set(overlaySettings.get().withCode(null)));
            JsonObject result = structured(callTool("get_script", object("type", "OVERLAY")));
            check(result.has("code") && result.get("code").isJsonNull(), result.toString());
        });

        diagnostics.step("save and read scripts", () -> {
            String code = "overlay.add(\"mcp\");";
            JsonObject ref = object("type", "OVERLAY");
            JsonObject args = new JsonObject();
            args.add("ref", ref);
            args.addProperty("code", code);
            JsonObject saved = structured(callTool("save_script", args));
            check(saved.get("ok").getAsBoolean(), saved.toString());
            check(structured(callTool("get_script", ref)).get("code").getAsString().equals(code), "get_script");
            check(context.computeOnClient(mc -> code.equals(overlaySettings.get().code())), "config code");

            boolean listed = false;
            for (JsonElement item : structured(callTool("list_scripts", new JsonObject())).getAsJsonArray("items")) {
                listed |= item.getAsJsonObject().get("type").getAsString().equals("OVERLAY");
            }
            check(listed, "overlay is not listed");

            args.addProperty("code", "overlay.noSuchMethod();");
            check(!structured(callTool("save_script", args)).get("ok").getAsBoolean(), "invalid script saved");
            JsonObject last = structured(callTool("get_last_attempted_script", ref));
            diagnostics.record("last-attempted", last);
            check(last.toString().contains("noSuchMethod"), last.toString());
            check(context.computeOnClient(mc -> code.equals(overlaySettings.get().code())), "invalid script replaced config code");
        });
    }

    private void exec(String code) {
        JsonObject result = structured(callTool("exec_code", object("code", code)));
        check(result.get("ok").getAsBoolean(), result.toString());
    }

    private String readResource(String uri) {
        JsonObject params = new JsonObject();
        params.addProperty("uri", uri);
        JsonArray contents = rpc("resources/read", params).getAsJsonArray("contents");
        check(contents.size() == 1, uri + " " + contents);
        return contents.get(0).getAsJsonObject().get("text").getAsString();
    }

    private JsonObject callTool(String name, JsonObject arguments) {
        JsonObject params = new JsonObject();
        params.addProperty("name", name);
        params.add("arguments", arguments);
        return rpc("tools/call", params);
    }

    private JsonObject rpc(String method, JsonObject params) {
        JsonObject request = new JsonObject();
        request.addProperty("jsonrpc", "2.0");
        request.addProperty("id", ++id);
        request.addProperty("method", method);
        request.add("params", params);
        HttpRequest httpRequest = HttpRequest.newBuilder(endpoint)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(request.toString()))
                .build();

        // the client thread must keep ticking while the server waits for it
        CompletableFuture<HttpResponse<String>> future = client.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofString());
        context.waitFor(mc -> future.isDone());
        HttpResponse<String> response = future.join();
        check(response.statusCode() == 200, method + " status " + response.statusCode() + " " + response.body());
        JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
        if (body.has("error")) {
            // a JSON-RPC error, return it like a tool error
            JsonObject error = new JsonObject();
            error.addProperty("isError", true);
            error.add("error", body.get("error"));
            return error;
        }
        return body.getAsJsonObject("result");
    }

    private static JsonObject structured(JsonObject result) {
        check(!isError(result), result.toString());
        return result.getAsJsonObject("structuredContent");
    }

    private static boolean isError(JsonObject result) {
        return result.has("isError") && result.get("isError").getAsBoolean();
    }

    private static String exampleType(String uri) {
        if (uri.endsWith("/villager-roller/00-status-overlay")) {
            return "OVERLAY";
        }
        String directory = uri.substring("cheatutils://docs/examples/".length(), uri.lastIndexOf('/'));
        return switch (directory) {
            case "block-automation" -> "BLOCK_AUTOMATION";
            case "events-scripting" -> "EVENTS";
            case "keybindings", "other" -> "KEYBINDING";
            case "status-overlay" -> "OVERLAY";
            case "villager-roller" -> "VILLAGER_ROLLER";
            default -> null;
        };
    }

    private static JsonObject object(String... pairs) {
        JsonObject object = new JsonObject();
        for (int i = 0; i < pairs.length; i += 2) {
            object.addProperty(pairs[i], pairs[i + 1]);
        }
        return object;
    }

    private static URI getEndpoint() {
        HttpServer server = (HttpServer) read(WebServer.class, "server", WebServer.INSTANCE);
        check(server != null, "HTTP server is not running");
        InetAddress loopback = InetAddress.getLoopbackAddress();
        String host = loopback.getHostAddress().contains(":") ? "[" + loopback.getHostAddress() + "]" : loopback.getHostAddress();
        return URI.create(String.format(Locale.ROOT, "http://%s:%d/mcp", host, server.getAddress().getPort()));
    }

    private static EditBox chatInput(Minecraft mc) {
        return (EditBox) read(ChatScreen.class, "input", mc.screen);
    }

    private static Object read(Class<?> clazz, String name, Object instance) {
        try {
            Field field = clazz.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
