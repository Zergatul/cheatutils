package com.zergatul.cheatutils.web;

import com.google.common.net.InetAddresses;
import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.configs.modules.CoreConfig;

import java.io.IOException;
import java.net.*;

public final class HttpServerBinding {

    public static InetSocketAddress resolve(CoreConfig config) throws SocketException {
        return switch (config.listenMode()) {
            case LOCALHOST -> new InetSocketAddress(InetAddress.getLoopbackAddress(), config.port());
            case ALL -> new InetSocketAddress(config.port());
            case SPECIFIC -> {
                InetAddress address = InetAddresses.forString(config.listenIp());
                // NetworkInterface.getByInetAddress works only for 127.0.0.1, but not for other addresses from 127.0.0.0/8
                boolean cannotUseAddress =
                        address.isAnyLocalAddress() ||
                        address.isMulticastAddress() ||
                        (!address.isLoopbackAddress() && NetworkInterface.getByInetAddress(address) == null);
                if (cannotUseAddress) {
                    throw new IllegalArgumentException("Expected an IP address assigned to this computer.");
                }
                yield new InetSocketAddress(address, config.port());
            }
        };
    }

    static HttpServer bind(InetSocketAddress base) throws IOException {
        HttpServer server = HttpServer.create();
        try {
            int lastPort = Math.min(base.getPort() + 99, 65535);
            for (int port = base.getPort(); ; port++) {
                try {
                    server.bind(new InetSocketAddress(base.getAddress(), port), 0);
                    return server;
                } catch (BindException e) {
                    if (port == lastPort) {
                        throw e;
                    }
                }
            }
        } catch (IOException e) {
            server.stop(0);
            throw e;
        }
    }
}