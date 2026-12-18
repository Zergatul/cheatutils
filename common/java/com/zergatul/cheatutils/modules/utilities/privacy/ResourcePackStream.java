package com.zergatul.cheatutils.modules.utilities.privacy;

import org.apache.http.HttpException;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.HttpVersion;
import org.apache.http.config.MessageConstraints;
import org.apache.http.impl.DefaultBHttpClientConnection;
import org.apache.http.message.BasicHttpRequest;
import org.apache.http.protocol.HTTP;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URI;
import java.util.List;
import java.util.Map;

// Read the response on the download worker. Never buffer a whole pack in memory.
// 1.21.1: Minecraft doesn't ship Netty's HTTP codec, use Apache HttpCore instead.
final class ResourcePackStream extends InputStream {

    private final DefaultBHttpClientConnection codec = new DefaultBHttpClientConnection(
            8192, null, null, MessageConstraints.custom().setMaxLineLength(8192).setMaxHeaderCount(100).build());
    private Socket socket;
    private InputStream content;

    public HttpResponse open(URI uri, InetSocketAddress address, Proxy proxy, Map<String, List<String>> headers) throws IOException {
        socket = new Socket(proxy);
        socket.connect(address, 15000);
        socket.setSoTimeout(30000);
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            SSLSocket tls = (SSLSocket) factory.createSocket(socket, uri.getHost(), address.getPort(), true);
            socket = tls;
            SSLParameters parameters = tls.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(parameters);
            tls.startHandshake();
        }

        uri = URI.create(uri.toASCIIString());
        String path = uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) {
            path += "?" + uri.getRawQuery();
        }
        HttpRequest request = new BasicHttpRequest("GET", path, HttpVersion.HTTP_1_1);
        headers.forEach((name, values) -> values.forEach(value -> request.addHeader(name, value)));
        request.setHeader(HttpHeaders.HOST, uri.getRawAuthority());
        request.setHeader(HttpHeaders.CONNECTION, HTTP.CONN_CLOSE);

        try {
            codec.bind(socket);
            codec.sendRequestHeader(request);
            codec.flush();
            HttpResponse response = codec.receiveResponseHeader();
            codec.receiveResponseEntity(response);
            content = response.getEntity().getContent();
            return response;
        } catch (HttpException e) {
            throw new IOException("Invalid resource pack response", e);
        }
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
        return content.read(bytes, offset, length);
    }

    @Override
    public int read() throws IOException {
        return content.read();
    }

    @Override
    public void close() throws IOException {
        // don't close content, it reads the rest of the response
        if (socket != null) {
            socket.close();
        }
    }
}