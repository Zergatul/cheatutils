package com.zergatul.cheatutils.gametest.framework;

import com.zergatul.cheatutils.gametest.mixins.ConnectionAccessor;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.network.Connection;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Packets travel through Netty threads even in singleplayer. Barrier sends a marker after them and waits until it
 * arrives. Marker is not a packet: it is invisible to the game and to CheatUtils packet events.
 */
final class NetworkBarrier {

    private static final String HANDLER = "cheatutils_gametest";

    // number of checks instead of elapsed time, breakpoints should not break the test
    private static final int CHECK_INTERVAL_MS = 50;
    private static final int MAX_CHECKS = 200;

    private NetworkBarrier() {}

    /** Returns immediately when there is no connection anymore. Fails if packets are stuck in the working one. */
    static void await(Connection from, Connection to) {
        Channel source = ((ConnectionAccessor) from).getChannel_Test();
        Channel target = ((ConnectionAccessor) to).getChannel_Test();
        if (!isActive(source, target)) {
            return;
        }
        if (target.pipeline().get(HANDLER) == null) {
            // Netty skips handlers added from other threads until the event loop finishes with received packets
            target.eventLoop().submit(() -> addHandler(target)).syncUninterruptibly();
        }

        CompletableFuture<Void> delivered = new CompletableFuture<>();
        source.writeAndFlush(new Marker(delivered)).addListener(future -> {
            if (!future.isSuccess()) {
                delivered.completeExceptionally(future.cause());
            }
        });
        for (int i = 0; i < MAX_CHECKS; i++) {
            try {
                delivered.get(CHECK_INTERVAL_MS, TimeUnit.MILLISECONDS);
                return;
            } catch (TimeoutException | ExecutionException e) {
                if (!isActive(source, target)) {
                    return;
                }
                if (e instanceof ExecutionException) {
                    throw new AssertionError("Cannot send packets to the " + describe(to), e.getCause());
                }
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("Packets did not reach the " + describe(to) + " in " + MAX_CHECKS * CHECK_INTERVAL_MS + " ms");
    }

    private static boolean isActive(Channel source, Channel target) {
        return source.isActive() && target.isActive();
    }

    private static void addHandler(Channel channel) {
        // closed channel has no handlers
        if (channel.isActive()) {
            channel.pipeline().addBefore("packet_handler", HANDLER, new MarkerHandler());
        }
    }

    private static String describe(Connection receiver) {
        return switch (receiver.getReceiving()) {
            case SERVERBOUND -> "server";
            case CLIENTBOUND -> "client";
        };
    }

    private record Marker(CompletableFuture<Void> delivered) {}

    @ChannelHandler.Sharable
    private static final class MarkerHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext context, Object message) {
            if (message instanceof Marker marker) {
                marker.delivered.complete(null);
            } else {
                context.fireChannelRead(message);
            }
        }
    }
}