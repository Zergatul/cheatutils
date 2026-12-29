package com.zergatul.cheatutils.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

public class LocalFilesHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            Path mods = Minecraft.getInstance().gameDirectory.toPath().resolve("mods");
            Path path = resolveFile(mods, exchange.getRequestURI().getPath().substring("/local/".length()));
            if (path != null) {
                byte[] bytes = Files.readAllBytes(path);

                HttpHelper.setContentType(exchange, path.toString());

                exchange.sendResponseHeaders(200, bytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(bytes);
                os.close();
                exchange.close();
            } else {
                byte[] bytes = "File not found.".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain");
                exchange.sendResponseHeaders(HttpResponseCodes.NOT_FOUND, bytes.length);
                OutputStream stream = exchange.getResponseBody();
                stream.write(bytes);
                stream.close();
                exchange.close();
            }
        } catch (Throwable throwable) {
            WebHelper.sendException(exchange, throwable);
        }
    }

    static Path resolveFile(Path mods, String name) {
        try {
            Path relative = Path.of(name);
            if (relative.getRoot() != null) {
                return null;
            }
            for (Path part : relative) {
                if (part.toString().equals("..")) {
                    return null;
                }
            }

            Path root = mods.toRealPath();
            Path file = root.resolve(relative).toRealPath();
            return file.startsWith(root) && Files.isRegularFile(file) ? file : null;
        } catch (InvalidPathException | IOException ignored) {
            return null;
        }
    }
}