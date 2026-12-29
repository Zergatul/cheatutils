package com.zergatul.cheatutils.gametest;

import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.web.WebServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Checks that every path of the real web server rejects requests with unknown Host header.
 */
public class WebServerGameTest implements ClientGameTest {

    private ClientGameTestContext context;
    private int port;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext _ = context.worldBuilder().create()) {
            port = context.computeOnClient(mc -> getPort());

            diagnostics.step("known hosts", () -> {
                for (String host : List.of("localhost", "127.0.0.1", "[::1]")) {
                    for (String path : List.of("/api/core", "/api/code/token-types", "/llm/cheatutils-llm-guide.md")) {
                        checkStatus(200, path, host);
                    }
                }
            });

            diagnostics.step("unknown host", () -> {
                for (String path : List.of("/", "/index.html", "/api/core", "/api/missing", "/api/code/token-types",
                        "/assets/minecraft/textures/block/stone.png", "/textures/minecraft:textures/block/stone.png",
                        "/local/test.js", "/llm/cheatutils-llm-guide.md", "/llm/cheatutils-api.txt", "/mcp")) {
                    checkStatus(403, path, "example.com");
                }
            });
        }
    }

    private void checkStatus(int expected, String path, String host) {
        CompletableFuture<Integer> future = CompletableFuture.supplyAsync(() -> send(path, host + ":" + port));
        context.waitFor(mc -> future.isDone());
        int status = future.join();
        if (status != expected) {
            throw new AssertionError(path + " with host " + host + " returned " + status);
        }
    }

    // HttpClient doesn't allow to change the Host header
    private int send(String path, String host) {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            String request = "GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n";
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return Integer.parseInt(response.split(" ")[1]);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int getPort() {
        try {
            Field field = WebServer.class.getDeclaredField("server");
            field.setAccessible(true);
            HttpServer server = (HttpServer) field.get(WebServer.INSTANCE);
            if (server == null) {
                throw new AssertionError("HTTP server is not running");
            }
            return server.getAddress().getPort();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
