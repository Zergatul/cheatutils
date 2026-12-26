package com.zergatul.cheatutils.modules.utilities.privacy;

import io.netty.util.NetUtil;

import java.io.IOException;
import java.net.*;
import java.util.function.Consumer;

// Keep the protection (and the originating connection) with the URL through the prompt and download queue.
public final class ResourcePackUrl extends URLStreamHandler {

    private final Consumer<String> onBlocked;

    private ResourcePackUrl(Consumer<String> onBlocked) {
        this.onBlocked = onBlocked;
    }

    public static URL protect(URL url, Consumer<String> onBlocked) throws IOException {
        URI uri;
        try {
            uri = url.toURI();
        } catch (URISyntaxException e) {
            throw new IOException("Invalid resource pack URL: " + url, e);
        }
        validateTarget(uri);
        // Only parse literals on the client thread. The download worker resolves hostnames after acceptance.
        byte[] literal = NetUtil.createByteArrayFromIpAddressString(uri.getHost());
        if (literal != null) {
            checkAddress(uri, InetAddress.getByAddress(literal));
        }
        // 1.20.1: URL.of requires Java 20
        return new URL(null, uri.toString(), new ResourcePackUrl(onBlocked));
    }

    private static void validateTarget(URI uri) throws IOException {
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        String host = uri.getHost();
        if ((!https && !"http".equalsIgnoreCase(uri.getScheme())) || host == null || uri.getRawUserInfo() != null
                || uri.getPort() == 0 || uri.getPort() > 65535) {
            throw new IOException("Invalid resource pack URL: " + uri);
        }
    }

    static InetSocketAddress resolve(URI uri) throws IOException {
        validateTarget(uri);
        String host = uri.getHost();
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new IOException("Server sent resource pack URL with unresolvable host: " + host + "\n" + uri, e);
        }
        for (InetAddress address : addresses) {
            checkAddress(uri, address);
        }
        int port = uri.getPort() == -1 ? ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80) : uri.getPort();
        return new InetSocketAddress(addresses[0], port);
    }

    private static void checkAddress(URI uri, InetAddress address) throws IOException {
        if (address.isLoopbackAddress()) {
            throw new IOException("Server sent resource pack URL with loopback host: " + address + "\n" + uri);
        }
        // Inet6Address.isSiteLocalAddress() covers the deprecated site-local range, not unique-local addresses.
        if (address.isAnyLocalAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isMulticastAddress() || (address instanceof Inet6Address && (address.getAddress()[0] & 0xFE) == 0xFC)
                || NetworkInterface.getByInetAddress(address) != null) {
            throw new IOException("Server sent resource pack URL with LAN host: " + address + "\n" + uri);
        }
    }

    @Override
    protected URLConnection openConnection(URL url) {
        return openConnection(url, Proxy.NO_PROXY);
    }

    @Override
    protected URLConnection openConnection(URL url, Proxy proxy) {
        return new ResourcePackConnection(url, proxy, ResourcePackUrl::resolve, onBlocked);
    }
}