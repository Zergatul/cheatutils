package com.zergatul.cheatutils.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.adapters.ImmutableConfigAdapterFactory;
import com.zergatul.cheatutils.configs.adapters.ImmutableListSerializer;
import com.zergatul.cheatutils.configs.modules.CoreConfig;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class HttpServerBindingTests {

    private final Gson gson = new GsonBuilder()
            .registerTypeAdapterFactory(new ImmutableConfigAdapterFactory())
            .registerTypeAdapter(ImmutableList.class, new ImmutableListSerializer())
            .create();

    @Test
    public void legacyConfigKeepsSettingsAndUsesLocalhost() throws IOException {
        CoreConfig config = gson.fromJson("""
                {"port":8123,"advancedScripting":true}
                """, CoreConfig.class);
        assertEquals(CoreConfig.ListenMode.LOCALHOST, config.listenMode());
        assertEquals("127.0.0.1", config.listenIp());
        assertTrue(config.allowedHosts().isEmpty());
        assertTrue(config.advancedScripting());
        assertEquals(new InetSocketAddress(InetAddress.getLoopbackAddress(), 8123), HttpServerBinding.resolve(config));
    }

    @Test
    public void normalizesAllowedHosts() {
        CoreConfig config = gson.fromJson("""
                {"allowedHosts":[" My-PC ",null,"","nas.local","my-pc"]}
                """, CoreConfig.class);
        assertEquals(ImmutableList.from("my-pc", "nas.local"), config.allowedHosts());
        assertEquals(config, gson.fromJson(gson.toJson(config), CoreConfig.class));
    }

    @Test
    public void onlyAllUsesWildcard() throws IOException {
        CoreConfig config = CoreConfig.defaults().withListenMode(CoreConfig.ListenMode.ALL);
        assertTrue(HttpServerBinding.resolve(config).getAddress().isAnyLocalAddress());

        CoreConfig specific = config.withListenMode(CoreConfig.ListenMode.SPECIFIC);
        for (String ip : new String[] { "", "localhost", "0.0.0.0", "::", "224.0.0.1" }) {
            assertThrows(IllegalArgumentException.class, () -> HttpServerBinding.resolve(specific.withListenIp(ip)));
        }
    }

    @Test
    public void specificAddressSurvivesPortFallback() throws IOException {
        CoreConfig config = CoreConfig.defaults().withListenMode(CoreConfig.ListenMode.SPECIFIC);
        InetAddress ip = InetAddress.ofLiteral("127.0.0.1");
        try (ServerSocket occupied = new ServerSocket(0, 1, ip)) {
            assumeTrue(occupied.getLocalPort() <= 65535 - 99, "Need room for the fallback port range");
            InetSocketAddress address = HttpServerBinding.resolve(config.withPort(occupied.getLocalPort()));
            HttpServer server = HttpServerBinding.bind(address);
            try {
                assertEquals(ip, server.getAddress().getAddress());
                assertTrue(server.getAddress().getPort() > occupied.getLocalPort());
            } finally {
                server.stop(0);
            }
        }
    }
}