package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.extensions.ConnectionExtension;
import net.minecraft.ReportedException;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.NullMarked;

import java.util.List;

@NullMarked
public class PacketUtils {

    public static void send(LocalPlayer player, Packet<?> packet) {
        player.connection.getConnection().send(packet, null, true);
    }

    public static void send(LocalPlayer player, Packet<?>... packets) {
        Connection connection = player.connection.getConnection();
        for (int i = 0; i < packets.length; i++) {
            Packet<?> packet = packets[i];
            boolean flush = i == packets.length - 1;
            connection.send(packet, null, flush);
        }
    }

    public static void send(LocalPlayer player, List<Packet<?>> packets) {
        Connection connection = player.connection.getConnection();
        for (int i = 0; i < packets.size(); i++) {
            Packet<?> packet = packets.get(i);
            boolean flush = i == packets.size() - 1;
            connection.send(packet, null, flush);
        }
    }

    public static void send(List<CapturedClientPacket> packets) {
        for (int i = 0; i < packets.size(); i++) {
            CapturedClientPacket current = packets.get(i);
            boolean flush = i == packets.size() - 1 || packets.get(i + 1).connection() != current.connection();
            current.connection().send(current.packet(), null, flush);
        }
    }

    public static void sendWithBypass(LocalPlayer player, List<Packet<?>> packets) {
        Connection connection = player.connection.getConnection();
        ((ConnectionExtension) connection).setBypassSendPacketEvent_CU(true);
        try {
            for (int i = 0; i < packets.size(); i++) {
                Packet<?> packet = packets.get(i);
                boolean flush = i == packets.size() - 1;
                connection.send(packet, null, flush);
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

    // 1.21.1: no PacketProcessor; same logic as the task scheduled by net.minecraft.network.protocol.PacketUtils
    @SuppressWarnings("unchecked")
    private static <T extends PacketListener> void handle(T listener, Packet<?> rawPacket) {
        Packet<T> packet = (Packet<T>) rawPacket;
        if (!listener.shouldHandleMessage(packet)) {
            return;
        }

        try {
            if (Events.BeforeHandlePacketClientThread.trigger(listener, packet)) {
                packet.handle(listener);
            }
        } catch (Exception exception) {
            if (exception instanceof ReportedException reported && reported.getCause() instanceof OutOfMemoryError) {
                throw net.minecraft.network.protocol.PacketUtils.makeReportedException(exception, packet, listener);
            }

            listener.onPacketError(packet, exception);
        }
    }

    public record CapturedServerPacket(PacketListener listener, Packet<?> packet) {}
    public record CapturedClientPacket(Connection connection, Packet<?> packet) {}
}