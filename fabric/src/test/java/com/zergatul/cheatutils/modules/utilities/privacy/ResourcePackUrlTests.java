package com.zergatul.cheatutils.modules.utilities.privacy;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ResourcePackUrlTests {

    @Test
    public void rejectsLocalAddressesAndInvalidTargets() {
        for (String host : List.of("0.0.0.0", "127.0.0.1", "10.0.0.1", "192.168.1.2", "169.254.1.1",
                "[::]", "[::1]", "[fe80::1]", "[fc00::1]", "[fdff::1]", "[::ffff:127.0.0.1]")) {
            URI uri = URI.create("http://" + host + "/pack");
            assertThrows(IOException.class, () -> ResourcePackUrl.protect(uri.toURL(), message -> fail(message)), host);
            assertThrows(IOException.class, () -> ResourcePackUrl.resolve(uri), host);
        }
        for (String target : List.of("file:///pack", "http:/pack", "https://user@192.0.2.1/", "http://192.0.2.1:65536")) {
            URI uri = URI.create(target);
            assertThrows(IOException.class, () -> ResourcePackUrl.protect(uri.toURL(), message -> fail(message)), target);
            assertThrows(IOException.class, () -> ResourcePackUrl.resolve(uri), target);
        }
    }

    @Test
    public void defersHostnameChecksUntilConnect() throws IOException {
        List<String> blocked = new ArrayList<>();
        URL url = ResourcePackUrl.protect(URI.create("http://localhost:1/pack").toURL(), blocked::add);
        var connection = url.openConnection(Proxy.NO_PROXY);
        assertTrue(blocked.isEmpty());
        assertThrows(IOException.class, connection::connect);
        assertEquals(1, blocked.size());
        assertTrue(blocked.get(0).contains("loopback host"));
    }

    @Test
    public void keepsTheUrlAndInstallsTheGuardForVanillaDownloads() throws IOException {
        URL original = URI.create("https://192.0.2.1/path%20name?signature=a%2Fb").toURL();
        URL protectedUrl = ResourcePackUrl.protect(original, message -> fail(message));
        assertEquals(original.toString(), protectedUrl.toString());
        assertInstanceOf(ResourcePackConnection.class, protectedUrl.openConnection(Proxy.NO_PROXY));
        assertEquals(443, ResourcePackUrl.resolve(URI.create(original.toString())).getPort());
    }

    @Test
    public void checksEachHopAndStreamsTheFinalResponse() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        List<String> requests = new ArrayList<>();
        byte[] pack = new byte[20000];
        pack[pack.length - 1] = 123;
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().toString();
                requests.add(exchange.getRequestHeaders().getFirst("Host") + path);
                if (path.equals("/files/my%20pack.zip?signature=a%2Fb")) {
                    exchange.sendResponseHeaders(200, 0); // chunked
                    exchange.getResponseBody().write(pack);
                } else {
                    String location = switch (path) {
                        case "/start" -> "/next";
                        case "/next" -> "http://cdn.invalid/files/my%20pack.zip?old=1";
                        case "/files/my%20pack.zip?old=1" -> "?signature=a%2Fb#ignored";
                        default -> "http://[fd00::1]/private";
                    };
                    exchange.getResponseHeaders().set("Location", location);
                    exchange.sendResponseHeaders(302, -1);
                }
            }
        });
        server.start();
        try {
            List<String> checked = new ArrayList<>();
            List<String> blocked = new ArrayList<>();
            ResourcePackConnection.Resolver resolver = uri -> {
                checked.add(uri.getHost());
                return switch (uri.getHost()) {
                    case "packs.invalid", "cdn.invalid" -> server.getAddress();
                    default -> ResourcePackUrl.resolve(uri);
                };
            };
            var allowed = new ResourcePackConnection(URI.create("http://packs.invalid/start").toURL(), Proxy.NO_PROXY, resolver, blocked::add);
            allowed.setInstanceFollowRedirects(true);
            try (var input = allowed.getInputStream()) {
                assertArrayEquals(pack, input.readAllBytes());
            }
            assertTrue(blocked.isEmpty());
            assertEquals(List.of("packs.invalid", "packs.invalid", "cdn.invalid", "cdn.invalid"), checked);
            assertEquals(List.of(
                    "packs.invalid/start", "packs.invalid/next",
                    "cdn.invalid/files/my%20pack.zip?old=1", "cdn.invalid/files/my%20pack.zip?signature=a%2Fb"), requests);

            var rejected = new ResourcePackConnection(URI.create("http://packs.invalid/blocked").toURL(), Proxy.NO_PROXY, resolver, blocked::add);
            rejected.setInstanceFollowRedirects(true);
            assertThrows(IOException.class, rejected::getInputStream);
            assertEquals(1, blocked.size());
            assertTrue(blocked.get(0).contains("fd00::1"));
            assertEquals(5, requests.size());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void failsOnIncompleteAndInvalidResponses() throws Exception {
        assertEquals("pack", download("HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\npack"));
        assertEquals("pack", download("HTTP/1.1 200 OK\r\n\r\npack")); // ends with the connection
        assertThrows(IOException.class, () -> download("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\npack"));
        assertThrows(IOException.class, () -> download("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\npack\r\n"));
        assertThrows(IOException.class, () -> download("HTTP/1.1 200 OK\r\nX: " + "x".repeat(100000) + "\r\n\r\npack"));
        assertThrows(IOException.class, () -> download("HTTP/1.1 404 Not Found\r\nContent-Length: 4\r\n\r\npack"));
        assertThrows(IOException.class, () -> download("not http\r\n\r\n"));
        assertThrows(IOException.class, () -> download(""));
    }

    private static String download(String response) throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread thread = new Thread(() -> {
                try (Socket socket = server.accept()) {
                    byte[] request = new byte[8192];
                    int length = 0;
                    while (!new String(request, 0, length, StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) {
                        length += socket.getInputStream().read(request, length, request.length - length);
                    }
                    socket.getOutputStream().write(response.getBytes(StandardCharsets.US_ASCII));
                } catch (IOException ignored) {}
            });
            thread.start();
            var connection = new ResourcePackConnection(
                    URI.create("http://packs.invalid/pack").toURL(), Proxy.NO_PROXY,
                    uri -> (InetSocketAddress) server.getLocalSocketAddress(), message -> fail(message));
            try (var input = connection.getInputStream()) {
                return new String(input.readAllBytes(), StandardCharsets.US_ASCII);
            } finally {
                thread.join();
            }
        }
    }
}