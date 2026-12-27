package com.zergatul.cheatutils.modules.utilities.privacy;

import org.apache.http.Header;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpResponse;

import java.io.IOException;
import java.io.InputStream;
import java.net.*;
import java.util.function.Consumer;

/**
 * Adapter for Minecraft's HttpUtil.downloadFile. Vanilla still streams, size-checks, hashes and caches the pack.
 * Each GET connects to a checked address directly, keeping the original hostname for HTTP and TLS.
 */
public final class ResourcePackConnection extends HttpURLConnection {

    @FunctionalInterface
    interface Resolver {
        InetSocketAddress resolve(URI target) throws IOException;
    }

    private final Resolver resolver;
    private final Proxy proxy;
    private final Consumer<String> onBlocked;
    private ResourcePackStream stream;
    private long contentLength = -1;

    ResourcePackConnection(URL url, Proxy proxy, Resolver resolver, Consumer<String> onBlocked) {
        super(url);
        this.proxy = proxy;
        this.resolver = resolver;
        this.onBlocked = onBlocked;
    }

    @Override
    public void connect() throws IOException {
        if (connected) {
            return;
        }

        URI target = URI.create(url.toExternalForm());
        for (int redirects = 0; ; redirects++) {
            InetSocketAddress address;
            try {
                address = resolver.resolve(target);
            } catch (IOException e) {
                onBlocked.accept(e.getMessage());
                throw e;
            }

            ResourcePackStream response = new ResourcePackStream();
            try {
                HttpResponse headers = response.open(target, address, proxy, getRequestProperties());
                int status = headers.getStatusLine().getStatusCode();
                if (status == 200) {
                    contentLength = headers.getEntity().getContentLength();
                    stream = response;
                    connected = true;
                    return;
                }

                Header header = headers.getFirstHeader(HttpHeaders.LOCATION);
                String location = header == null ? null : header.getValue();
                if (!getInstanceFollowRedirects() || location == null || redirects >= 10
                        || (status != 301 && status != 302 && status != 303 && status != 307 && status != 308)) {
                    throw new IOException("Unexpected resource pack response: " + headers.getStatusLine());
                }

                try {
                    // URI.resolve treats a query-only reference as relative to the parent directory.
                    // Keep the original raw path, including any escaped characters in the file name.
                    URI next = location.startsWith("?")
                            ? URI.create(target.getScheme() + "://" + target.getRawAuthority() + target.getRawPath() + location)
                            : target.resolve(location);
                    if ("https".equalsIgnoreCase(target.getScheme()) && "http".equalsIgnoreCase(next.getScheme())) {
                        throw new IllegalArgumentException("HTTPS downgrade");
                    }
                    target = next;
                } catch (IllegalArgumentException e) {
                    String message = "Invalid resource pack redirect: " + location;
                    onBlocked.accept(message);
                    throw new IOException(message, e);
                }
            } finally {
                if (!connected) {
                    response.close();
                }
            }
        }
    }

    @Override
    public InputStream getInputStream() throws IOException {
        connect();
        return stream;
    }

    @Override
    public long getContentLengthLong() {
        return contentLength;
    }

    @Override
    public void disconnect() {
        if (connected) {
            connected = false;
            try {
                stream.close();
            } catch (IOException ignored) {}
        }
    }

    @Override
    public boolean usingProxy() {
        return proxy.type() != Proxy.Type.DIRECT;
    }
}