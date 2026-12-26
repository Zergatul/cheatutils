package com.zergatul.cheatutils.web;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class WebHelper {

    /**
     * Prevents other websites from sending requests on behalf of the user. Browsers don't allow them to set JSON
     * content type without our approval. Web app doesn't set content type, but its requests have our Origin.
     */
    public static void requireJsonOrSameOrigin(HttpExchange exchange) throws ApiException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
            return;
        }

        String origin = exchange.getRequestHeaders().getFirst("Origin");
        String host = exchange.getRequestHeaders().getFirst("Host");
        if (origin == null || host == null || !origin.equalsIgnoreCase("http://" + host)) {
            throw new ApiException("Content-Type must be application/json", HttpResponseCodes.BAD_REQUEST);
        }
    }

    public static void sendException(HttpExchange exchange, Throwable throwable) throws IOException {
        sendException(exchange, HttpResponseCodes.INTERNAL_SERVER_ERROR, throwable);
    }

    public static void sendException(HttpExchange exchange, int code, Throwable throwable) throws IOException {
        StringBuilder builder = new StringBuilder();

        Throwable current = throwable;
        while (true) {
            builder.append(current.getClass().getName()).append("\n");
            builder.append(current.getMessage()).append("\n");
            builder.append("**********").append("\n");

            for (StackTraceElement element : current.getStackTrace())
                builder.append("\tat ").append(element).append("\n");

            current = current.getCause();
            if (current != null) {
                builder.append("\n");
                builder.append("Caused by:\n");
            } else {
                break;
            }
        }

        byte[] bytes = builder.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(code, bytes.length);
        OutputStream stream = exchange.getResponseBody();
        stream.write(bytes);
        stream.close();
        exchange.close();
    }
}