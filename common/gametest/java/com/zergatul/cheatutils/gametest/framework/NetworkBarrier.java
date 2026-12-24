package com.zergatul.cheatutils.gametest.framework;

import com.zergatul.cheatutils.gametest.mixins.ConnectionAccessor;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.network.Connection;
import org.apache.logging.log4j.LogManager;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Packets travel through Netty threads even in singleplayer. Barrier sends a marker after them and waits until it
 * arrives. Marker is not a packet: it is invisible to the game and to CheatUtils packet events.
 */
final class NetworkBarrier {

    private static final String HANDLER = "cheatutils_gametest";
    private static final int TIMEOUT_MS = 1000;

    private NetworkBarrier() {}

    static void await(Connection from, Connection to) {
        Channel source = ((ConnectionAccessor) from).getChannel_Test();
        Channel target = ((ConnectionAccessor) to).getChannel_Test();
        if (!source.isActive() || !target.isActive()) {
            return;
        }
        if (target.pipeline().get(HANDLER) == null) {
            target.pipeline().addBefore("packet_handler", HANDLER, new MarkerHandler());
        }

        Marker marker = new Marker(new CountDownLatch(1));
        source.writeAndFlush(marker).addListener(future -> {
            if (!future.isSuccess()) {
                marker.latch.countDown(); // disconnected
            }
        });
        try {
            if (!marker.latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS) && source.isActive() && target.isActive()) {
                LogManager.getLogger(NetworkBarrier.class).warn("Packets were not delivered in {} ms", TIMEOUT_MS);
            }
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Marker(CountDownLatch latch) {}

    @ChannelHandler.Sharable
    private static final class MarkerHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext context, Object message) {
            if (message instanceof Marker marker) {
                marker.latch.countDown();
            } else {
                context.fireChannelRead(message);
            }
        }
    }
}