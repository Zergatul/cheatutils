package com.zergatul.cheatutils.web;

import com.sun.net.httpserver.HttpServer;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.CoreConfig;
import com.zergatul.cheatutils.mcp.McpHttpHandler;
import com.zergatul.cheatutils.modules.utilities.Core;
import com.zergatul.cheatutils.scripting.monaco.Integration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class WebServer {

    public static final WebServer INSTANCE = new WebServer();

    private final Logger logger = LogManager.getLogger(WebServer.class);
    // we may need more threads, but they will not eat CPU,
    // since most likely they will be waiting for Future to be completed in the main thread
    private final ExecutorService executor = Executors.newFixedThreadPool(8);
    private HttpServer server;
    private InetSocketAddress requestedAddress;
    private boolean closed;

    private WebServer() {
        Events.Close.add(this::onClose);
        Core.INSTANCE.getSettings().onChanged(this::onConfigUpdated);

        this.server = null;
        this.closed = false;
    }

    public synchronized void start() {
        if (this.closed) {
            return;
        }

        CoreConfig config = Core.INSTANCE.getSettings().get();
        InetSocketAddress address;
        try {
            address = HttpServerBinding.resolve(config);
        } catch (IllegalArgumentException | SocketException e) {
            // A saved address may no longer be assigned to this computer.
            logger.warn("Cannot use HTTP server IP {}. Using localhost instead. {}", config.listenIp(), e.getMessage());
            address = new InetSocketAddress(InetAddress.getLoopbackAddress(), config.port());
        }

        if (server != null) {
            if (address.equals(requestedAddress) || address.equals(server.getAddress())) {
                requestedAddress = address;
                return;
            }
            server.stop(1);
            server = null;
        }

        try {
            server = HttpServerBinding.bind(address);
            requestedAddress = address;
        } catch (IOException e) {
            logger.error("Cannot start HTTP server at {}.", address, e);
            return;
        }

        new Integration().attach(server, "/api/code/");
        server.createContext("/api/", new ApiHandler());
        server.createContext("/assets/", new AssetsHandler());
        server.createContext("/textures/", new TexturesHandler());
        server.createContext("/local/", new LocalFilesHandler());
        server.createContext("/llm/cheatutils-llm-guide.md", new LargeLanguageModelGuideHandler());
        server.createContext("/llm/cheatutils-api.txt", new ApiGenHandler());
        server.createContext("/mcp", new McpHttpHandler());
        server.createContext("/", new StaticFilesHandler());

        server.setExecutor(executor);
        server.start();

        logger.info("HTTP server started at {}", server.getAddress());
    }

    private void onConfigUpdated(CoreConfig prev, CoreConfig curr) {
        if (!prev.hasSameServerSettings(curr)) {
            // Let the settings response reach the browser before restarting the listener.
            CompletableFuture.delayedExecutor(250, TimeUnit.MILLISECONDS).execute(this::start);
        }
    }

    private synchronized void onClose() {
        this.closed = true;

        if (this.server != null) {
            this.server.stop(1);
            this.server = null;
        }

        this.executor.shutdownNow();
    }
}