package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.clienttest.mixins.EventExecutorAccessor;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.AfterSendPlayerPosExecutor;
import net.minecraft.client.Minecraft;

import java.util.Queue;

/**
 * Triggers mod events of a client tick in the order the game triggers them. Vanilla tick logic doesn't run: entities
 * don't move, player doesn't process input, position packet is not sent.
 */
public final class ClientTicks {

    private ClientTicks() {}

    /** One tick, including the player steps only while in a world. */
    public static void run() {
        start();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            afterPlayerAiStep();
            sendPlayerPosition();
        }
        end();
    }

    /** Start of {@code Minecraft.tick}, triggers {@code InGameTickStart} too. */
    public static void start() {
        Events.ClientTickStart.trigger();
    }

    /** End of {@code LocalPlayer.aiStep}, where modules decide what to do in this tick. */
    public static void afterPlayerAiStep() {
        Events.AfterPlayerAiStep.trigger();
    }

    /**
     * Events around the player position packet in {@code LocalPlayer.sendChanges}: fake rotation is applied and
     * restored, actions queued for after the packet run. The packet itself is not sent.
     */
    public static void sendPlayerPosition() {
        Events.BeforeSendPlayerPos.trigger();
        Events.AfterSendPlayerPos.trigger();
    }

    /** End of {@code Minecraft.tick}, triggers {@code InGameTickEnd} too. */
    public static void end() {
        Events.ClientTickEnd.trigger();
    }

    /**
     * Actions modules queued for after the next position packet, like item use. Test can drop them to keep the world
     * unchanged between ticks.
     */
    public static Queue<Runnable> afterPlayerPositionActions() {
        return ((EventExecutorAccessor) AfterSendPlayerPosExecutor.INSTANCE).getQueue_Test();
    }
}