package com.zergatul.cheatutils.web;

import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.modules.CoreConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AllowedHostsFilterTests {

    private volatile CoreConfig config = CoreConfig.defaults();
    private HttpServer server;

    @BeforeEach
    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        }).getFilters().add(new AllowedHostsFilter(() -> config));
        server.start();
    }

    @AfterEach
    public void stop() {
        server.stop(0);
    }

    @ParameterizedTest
    @EnumSource(CoreConfig.ListenMode.class)
    public void alwaysAcceptsIpAddressesAndLocalhost(CoreConfig.ListenMode mode) throws IOException {
        config = config.withListenMode(mode);
        for (String host : new String[] {
                "localhost", "LocalHost:5005", "127.0.0.1", "192.168.1.10:5005", "[::1]", "[::1]:5005", "[fe80::1234]:5005"
        }) {
            assertEquals(200, send("Host: " + host), host);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CoreConfig.ListenMode.class, names = "LOCALHOST", mode = EnumSource.Mode.EXCLUDE)
    public void acceptsAllowedHosts(CoreConfig.ListenMode mode) throws IOException {
        config = config.withListenMode(mode);
        assertEquals(403, send("Host: my-pc:5005"));

        config = config.withAllowedHosts(ImmutableList.from("My-PC"));
        assertEquals(200, send("Host: my-pc:5005"));
        assertEquals(200, send("Host: MY-PC"));
        assertEquals(403, send("Host: my-pc.example.com:5005"));
    }

    @Test
    public void ignoresAllowedHostsInLocalhostMode() throws IOException {
        config = config.withAllowedHosts(ImmutableList.from("my-pc"));
        assertEquals(403, send("Host: my-pc:5005"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Host: example.com:5005", "Host: localhost.example.com", "Host: 127.0.0.1.example.com:5005",
            "Host: example.com:80:80", "Host: [example.com]", "Host:", "X-Other: localhost"
    })
    public void rejectsOtherHosts(String header) throws IOException {
        config = config.withListenMode(CoreConfig.ListenMode.ALL).withAllowedHosts(ImmutableList.from("my-pc"));
        assertEquals(403, send(header));
    }

    // HttpClient doesn't allow to change the Host header
    private int send(String header) throws IOException {
        try (Socket socket = new Socket(server.getAddress().getAddress(), server.getAddress().getPort())) {
            String request = "GET / HTTP/1.1\r\n" + header + "\r\nConnection: close\r\n\r\n";
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return Integer.parseInt(response.split(" ")[1]);
        }
    }
}
