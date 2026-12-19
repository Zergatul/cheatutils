package com.zergatul.cheatutils.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.web.WebServer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.GrassColor;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;

/**
 * Requests block models and their textures the way the block preview on the web page does.
 * Heads are not part of the block atlas: their texture can be requested before the game loaded it.
 */
public class BlockModelGameTest implements FabricClientGameTest {

    private static final Identifier DRAGON = Identifier.withDefaultNamespace("textures/entity/enderdragon/dragon.png");

    private final HttpClient client = HttpClient.newHttpClient();
    private ClientGameTestContext context;
    private String endpoint;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            endpoint = context.computeOnClient(mc -> getEndpoint());

            for (String id : List.of("stone", "chest", "red_bed", "white_banner", "decorated_pot", "oak_sign",
                    "dragon_head", "player_head", "piglin_head", "skeleton_skull", "creeper_wall_head")) {
                diagnostics.step(id, () -> checkModel(id));
            }

            diagnostics.step("head uses its own texture", () -> {
                JsonArray quads = getModel("dragon_head");
                check(location(quads).equals(DRAGON.toString()), location(quads));
            });

            diagnostics.step("tinted blocks", () -> {
                // unpowered wire is dark red, its overlay layer is not tinted
                check(colors("redstone_wire").equals(Set.of("255 255 255", "76 0 0")), colors("redstone_wire").toString());
                String grass = context.computeOnClient(mc -> {
                    int color = GrassColor.getDefaultColor();
                    return (color >> 16 & 255) + " " + (color >> 8 & 255) + " " + (color & 255);
                });
                check(colors("short_grass").equals(Set.of(grass)), colors("short_grass").toString());
                // flowers are not tinted, stems are
                check(colors("pink_petals").equals(Set.of("255 255 255", grass)), colors("pink_petals").toString());
            });

            diagnostics.step("texture that is not loaded yet", () -> {
                context.runOnClient(mc -> mc.getTextureManager().release(DRAGON));
                BufferedImage image = readImage(await(send("/textures/" + DRAGON)));
                check(image.getWidth() == 256 && image.getHeight() == 256, image.getWidth() + "x" + image.getHeight());
            });

            diagnostics.step("small texture after screenshot", () -> {
                context.takeScreenshot("block-model");
                BufferedImage image = readImage(await(send("/textures/minecraft:textures/entity/creeper/creeper.png")));
                check(image.getWidth() == 64 && image.getHeight() == 32, image.getWidth() + "x" + image.getHeight());
                // front side of the head
                for (int y = 8; y < 16; y++) {
                    for (int x = 8; x < 16; x++) {
                        check(image.getRGB(x, y) >>> 24 == 0xFF, "transparent pixel " + x + " " + y);
                    }
                }
            });
        }
    }

    private void checkModel(String id) {
        JsonArray quads = getModel(id);
        check(!quads.isEmpty(), "no quads");

        // 26.4 submits the actual block model. Older branches fit the item model into a unit cube.
        // Some parts extend outside the block, e.g. the banner pole and the dragon's snout.
        float extent = switch (id) {
            case "white_banner" -> 44f / 16 * (2f / 3) - 0.5f;
            case "decorated_pot" -> 0.75f;
            case "oak_sign" -> 7f / 12;
            case "dragon_head" -> 24f / 16 * 0.75f;
            case "player_head" -> 0.5f + 0.25f / 16;
            case "piglin_head" -> 0.54f;
            default -> 0.5f;
        };
        float max = 0;
        String location = location(quads);
        for (JsonElement quad : quads) {
            check(quad.getAsJsonObject().get("location").getAsString().equals(location), "different textures");
            JsonArray vertices = quad.getAsJsonObject().getAsJsonArray("vertices");
            check(vertices.size() == 4, "vertices " + vertices.size());
            for (JsonElement element : vertices) {
                for (String axis : List.of("x", "y", "z")) {
                    float value = element.getAsJsonObject().get(axis).getAsFloat();
                    max = Math.max(max, Math.abs(value));
                }
            }
        }

        check(max <= extent + 0.001f && max >= extent - 0.01f, "unexpected model extent " + max);
        readImage(await(send("/textures/" + location)));
    }

    private JsonArray getModel(String id) {
        HttpResponse<byte[]> response = await(send("/api/block-model/minecraft:" + id));
        check(response.statusCode() == 200, "status " + response.statusCode());
        return JsonParser.parseString(new String(response.body())).getAsJsonArray();
    }

    private Set<String> colors(String id) {
        Set<String> result = new HashSet<>();
        for (JsonElement quad : getModel(id)) {
            for (JsonElement element : quad.getAsJsonObject().getAsJsonArray("vertices")) {
                JsonObject vertex = element.getAsJsonObject();
                result.add(vertex.get("r").getAsInt() + " " + vertex.get("g").getAsInt() + " " + vertex.get("b").getAsInt());
            }
        }
        return result;
    }

    private static String location(JsonArray quads) {
        JsonObject quad = quads.get(0).getAsJsonObject();
        return quad.get("location").getAsString();
    }

    private static BufferedImage readImage(HttpResponse<byte[]> response) {
        check(response.statusCode() == 200, "status " + response.statusCode());
        try {
            return ImageIO.read(new ByteArrayInputStream(response.body()));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private CompletableFuture<HttpResponse<byte[]>> send(String path) {
        return client.sendAsync(HttpRequest.newBuilder(URI.create(endpoint + path)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpResponse<byte[]> await(CompletableFuture<HttpResponse<byte[]>> future) {
        context.waitFor(mc -> future.isDone());
        return future.join();
    }

    private static String getEndpoint() {
        try {
            Field field = WebServer.class.getDeclaredField("server");
            field.setAccessible(true);
            HttpServer server = (HttpServer) field.get(WebServer.INSTANCE);
            check(server != null, "HTTP server is not running");
            String host = InetAddress.getLoopbackAddress().getHostAddress();
            return String.format(Locale.ROOT, "http://%s:%d", host.contains(":") ? "[" + host + "]" : host, server.getAddress().getPort());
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