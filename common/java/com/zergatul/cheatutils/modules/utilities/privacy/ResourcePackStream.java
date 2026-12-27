package com.zergatul.cheatutils.modules.utilities.privacy;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.*;
import io.netty.util.ReferenceCountUtil;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URI;
import java.util.List;
import java.util.Map;

// Run Netty's HTTP codec synchronously on the download worker. Never buffer a whole pack in memory.
final class ResourcePackStream extends InputStream {

    private final EmbeddedChannel codec = new EmbeddedChannel(new HttpClientCodec());
    private Socket socket;
    private HttpContent chunk;
    private boolean finished;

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
        FullHttpRequest request = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, path);
        headers.forEach((name, values) -> request.headers().set(name, values));
        request.headers().set(HttpHeaderNames.HOST, uri.getRawAuthority());
        request.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        codec.writeOutbound(request);
        ByteBuf buffer;
        while ((buffer = codec.readOutbound()) != null) {
            try {
                buffer.readBytes(socket.getOutputStream(), buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }

        HttpObject message = next();
        if (message instanceof HttpResponse response) {
            return response;
        }
        ReferenceCountUtil.release(message);
        throw new IOException("Expected HTTP response");
    }

    private HttpObject next() throws IOException {
        HttpObject message;
        while ((message = codec.readInbound()) == null) {
            if (!codec.isOpen()) {
                throw new EOFException("Incomplete resource pack response");
            }
            byte[] bytes = new byte[8192];
            int count = socket.getInputStream().read(bytes);
            if (count == -1) {
                codec.finish();
            } else {
                codec.writeInbound(Unpooled.wrappedBuffer(bytes, 0, count));
            }
        }
        if (message.decoderResult().isFailure()) {
            Throwable cause = message.decoderResult().cause();
            ReferenceCountUtil.release(message);
            throw new IOException("Invalid resource pack response", cause);
        }
        return message;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }
        while (!finished) {
            if (chunk == null) {
                chunk = (HttpContent) next();
            }
            ByteBuf data = chunk.content();
            if (data.isReadable()) {
                int count = Math.min(length, data.readableBytes());
                data.readBytes(bytes, offset, count);
                return count;
            }
            finished = chunk instanceof LastHttpContent;
            chunk.release();
            chunk = null;
        }
        return -1;
    }

    @Override
    public int read() throws IOException {
        byte[] bytes = new byte[1];
        return read(bytes, 0, 1) == -1 ? -1 : Byte.toUnsignedInt(bytes[0]);
    }

    @Override
    public void close() throws IOException {
        finished = true;
        try {
            ReferenceCountUtil.release(chunk);
            chunk = null;
            codec.finishAndReleaseAll();
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
    }
}