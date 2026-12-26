package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.extensions.ConnectionExtension;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.NullMarked;

import java.util.List;

@NullMarked
public class PacketUtils {

    private static final Logger logger = LogManager.getLogger(PacketUtils.class);

    // 1.20.1: Connection always flushes after every packet

    public static void send(LocalPlayer player, Packet<?> packet) {
        player.connection.getConnection().send(packet);
    }

    public static void send(LocalPlayer player, Packet<?>... packets) {
        Connection connection = player.connection.getConnection();
        for (Packet<?> packet : packets) {
            connection.send(packet);
        }
    }

    public static void send(LocalPlayer player, List<Packet<?>> packets) {
        Connection connection = player.connection.getConnection();
        for (Packet<?> packet : packets) {
            connection.send(packet);
        }
    }

    public static void send(List<CapturedClientPacket> packets) {
        for (CapturedClientPacket current : packets) {
            current.connection().send(current.packet());
        }
    }

    public static void sendWithBypass(LocalPlayer player, List<Packet<?>> packets) {
        Connection connection = player.connection.getConnection();
        ((ConnectionExtension) connection).setBypassSendPacketEvent_CU(true);
        try {
            for (Packet<?> packet : packets) {
                connection.send(packet);
            }
        } finally {
            ((ConnectionExtension) connection).setBypassSendPacketEvent_CU(false);
        }
    }

    public static void receive(LocalPlayer player, List<Packet<?>> packets) {
        receive(player.connection, packets);
    }

    public static void receive(PacketListener listener, List<? extends Packet<?>> packets) {
        ClientThread.assertCurrent();

        for (Packet<?> packet : packets) {
            handle(listener, packet);
        }
    }

    public static void receive(List<CapturedServerPacket> packets) {
        ClientThread.assertCurrent();

        for (CapturedServerPacket entry : packets) {
            handle(entry.listener, entry.packet);
        }
    }

    // 1.20.1: no PacketProcessor; same logic as the task scheduled by net.minecraft.network.protocol.PacketUtils
    @SuppressWarnings("unchecked")
    private static <T extends PacketListener> void handle(T listener, Packet<?> rawPacket) {
        Packet<T> packet = (Packet<T>) rawPacket;
        if (!listener.isAcceptingMessages()) {
            return;
        }

        try {
            if (Events.BeforeHandlePacketClientThread.trigger(listener, packet)) {
                packet.handle(listener);
            }
        } catch (Exception exception) {
            if (listener.shouldPropagateHandlingExceptions()) {
                throw exception;
            }

            logger.error("Failed to handle packet {}, suppressing error", packet, exception);
        }
    }

    public record CapturedServerPacket(PacketListener listener, Packet<?> packet) {}
    public record CapturedClientPacket(Connection connection, Packet<?> packet) {}
}