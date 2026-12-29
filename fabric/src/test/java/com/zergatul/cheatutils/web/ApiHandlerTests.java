package com.zergatul.cheatutils.web;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ApiHandlerTests {

    private static final String BODY = "{\"value\":1}";

    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;
    private String origin;

    @BeforeAll
    public static void init() {
        WebApiRegistry.INSTANCE.register(new EchoWebApi());
    }

    @BeforeEach
    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/", new ApiHandler());
        server.start();
        origin = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    public void stop() {
        server.stop(0);
    }

    @Test
    public void acceptsRequestsFromWebApp() throws Exception {
        assertResponse(200, BODY, send("POST", "echo-test", "Origin", origin));
        assertResponse(200, "id" + BODY, send("PUT", "echo-test/id", "Origin", origin));
    }

    @Test
    public void acceptsJsonFromOtherClients() throws Exception {
        assertResponse(200, BODY, send("POST", "echo-test", "Content-Type", "application/json; charset=UTF-8"));
        assertResponse(200, "id" + BODY, send("PUT", "echo-test/id", "Content-Type", "application/json"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "http://example.com", "null", "{origin}0", "https://localhost" })
    public void rejectsRequestsFromOtherWebsites(String other) throws Exception {
        other = other.replace("{origin}", origin);
        assertEquals(400, send("POST", "echo-test", "Origin", other).statusCode());
        assertEquals(400, send("PUT", "echo-test/id", "Origin", other).statusCode());
    }

    @Test
    public void unknownRoute() throws Exception {
        assertEquals(404, send("POST", "missing-test", "Origin", origin).statusCode());
    }

    private HttpResponse<String> send(String method, String path, String header, String value) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(origin + "/api/" + path))
                .header(header, value)
                .method(method, HttpRequest.BodyPublishers.ofString(BODY))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void assertResponse(int status, String body, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(body, response.body());
    }

    private static class EchoWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "echo-test";
        }

        @Override
        public String post(String body) {
            return body;
        }

        @Override
        public String put(String id, String body) {
            return id + body;
        }
    }
}
