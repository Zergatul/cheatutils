package com.zergatul.cheatutils.clienttest;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

import java.util.ArrayList;
import java.util.List;

/**
 * Client connection backed by an in-memory channel. Packets go through vanilla {@link Connection#send} with its
 * mixins, and stay in the channel without encoding, until the test takes them.
 */
public final class TestConnection {

    private final Connection connection = new Connection(PacketFlow.CLIENTBOUND);
    private final EmbeddedChannel channel = new EmbeddedChannel(connection);

    public Connection connection() {
        return connection;
    }

    /** Packets sent since the previous call, oldest first. */
    public List<Packet<?>> takeSentPackets() {
        List<Packet<?>> packets = new ArrayList<>();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            packets.add((Packet<?>) message);
        }
        return packets;
    }

    public void clearSentPackets() {
        channel.outboundMessages().clear();
    }

    public void close() {
        channel.finishAndReleaseAll();
    }
}