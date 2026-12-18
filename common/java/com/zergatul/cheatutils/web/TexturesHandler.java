package com.zergatul.cheatutils.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.render.gl.TextureUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;

public class TexturesHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String id = exchange.getRequestURI().getPath().substring("/textures/".length());
        ResourceLocation location = ResourceLocation.parse(id);

        CompletableFuture<byte[]> pngFuture = new CompletableFuture<>();
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            try {
                // getTexture loads the texture if it wasn't used yet, this works only in the render thread
                TextureManager textureManager = Minecraft.getInstance().getTextureManager();
                AbstractTexture texture = textureManager.getTexture(location);
                pngFuture.complete(TextureUtils.toPng(texture));
            } catch (Throwable e) {
                pngFuture.completeExceptionally(e);
            }
        });

        try {
            byte[] png = pngFuture.get();
            if (png == null) {
                exchange.sendResponseHeaders(500, 0);
            } else {
                HttpHelper.setContentType(exchange, "1.png");
                HttpHelper.setCacheControl(exchange);
                exchange.sendResponseHeaders(200, png.length);
                OutputStream os = exchange.getResponseBody();
                os.write(png);
                os.close();
            }
        } catch (Throwable e) {
            WebHelper.sendException(exchange, e);
        }

        exchange.close();
    }
}