package com.zergatul.cheatutils.controllers;

import com.zergatul.cheatutils.common.Events;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.util.Util;

public class TpsCounterController {

    public static final TpsCounterController INSTANCE = new TpsCounterController();

    private static final int SIZE = 20;

    private final long[] localTime = new long[SIZE];
    private final long[] gameTime = new long[SIZE];
    private int counter;

    private TpsCounterController() {
        Events.ClientPlayerLoggingIn.add(this::onLoggingIn);
        Events.BeforeHandlePacketClientThread.add(this::onServerPacket);
        Events.DimensionChange.add(this::onDimensionChange);
        Events.ClientPlayerLoggingOut.add(this::onLoggingOut);
    }

    public double getTps() {
        if (counter < 2) {
            return 0;
        }

        int from = counter < 20 ? 0 : counter % 20;
        int to = counter < 20 ? counter - 1 : (counter - 1) % 20;
        long ns = localTime[to] - localTime[from];
        long ticks = gameTime[to] - gameTime[from];
        return ticks / (ns / 1e9);
    }

    public void processGameTime(final long ticks) {
        localTime[counter % SIZE] = Util.getNanos();
        gameTime[counter % SIZE] = ticks;
        counter++;
    }

    private void onLoggingIn(Connection connection) {
        counter = 0;
    }

    private void onLoggingOut() {
        counter = 0;
    }

    private void onDimensionChange() {
        counter = 0;
    }

    private boolean onServerPacket(PacketListener listener, Packet<?> packet) {
        if (packet instanceof ClientboundSetTimePacket setTimePacket) {
            processGameTime(setTimePacket.gameTime());
        }
        return true;
    }
}