package com.zergatul.cheatutils.web;

import com.google.common.net.HostAndPort;
import com.google.common.net.InetAddresses;
import com.sun.net.httpserver.Filter;
import com.sun.net.httpserver.HttpExchange;
import com.zergatul.cheatutils.configs.modules.CoreConfig;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Prevents DNS rebinding: a malicious website can point its own domain to this computer after the page is loaded.
 * Then the browser treats requests to our server as same-origin, but Host still contains the domain of the website.
 * IP addresses and localhost don't depend on DNS records of other people, so they are always safe.
 */
public class AllowedHostsFilter extends Filter {

    private final Supplier<CoreConfig> config;

    public AllowedHostsFilter(Supplier<CoreConfig> config) {
        this.config = config;
    }

    @Override
    public String description() {
        return "Rejects requests with unknown Host header";
    }

    @Override
    public void doFilter(HttpExchange exchange, Chain chain) throws IOException {
        if (isAllowed(exchange.getRequestHeaders().getFirst("Host"))) {
            chain.doFilter(exchange);
            return;
        }

        byte[] bytes = """
                This host name is not allowed.
                Open CheatUtils by IP address or localhost, or add the host name to Allowed Hosts in the Core module.
                """.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(HttpResponseCodes.FORBIDDEN, bytes.length);
        OutputStream stream = exchange.getResponseBody();
        stream.write(bytes);
        stream.close();
        exchange.close();
    }

    private boolean isAllowed(String header) {
        if (header == null) {
            return false;
        }

        String host;
        try {
            host = HostAndPort.fromString(header).getHost().toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return false;
        }

        if (host.equals("localhost") || InetAddresses.isInetAddress(host)) {
            return true;
        }

        CoreConfig config = this.config.get();
        return config.listenMode() != CoreConfig.ListenMode.LOCALHOST && config.allowedHosts().contains(host);
    }
}
