package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.utils.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One test's use of the shared minimal client. Start outside a world and close with JUnit
 * {@code @AutoClose} or try-with-resources. Modules and settings survive disconnects.
 */
public final class ClientSession implements AutoCloseable {

    private final Minecraft mc = ClientTestEnvironment.minecraft();
    private @Nullable ClientWorld world;

    /** Join an empty Overworld with chunks loaded from -chunkRadius to chunkRadius on both axes. */
    public ClientWorld join(int chunkRadius) {
        if (mc.level != null) {
            throw new IllegalStateException("Disconnect before joining another world");
        }
        if (chunkRadius < 0) {
            throw new IllegalArgumentException("chunkRadius");
        }
        world = new ClientWorld(chunkRadius, Level.OVERWORLD, null);
        return world;
    }

    /** Replace the level and player on the same connection, as in ClientPacketListener.handleRespawn. */
    public ClientWorld changeDimension(ResourceKey<Level> dimension) {
        ClientWorld previous = currentWorld();
        if (previous.level().dimension() == dimension) {
            throw new IllegalArgumentException("Already in " + dimension);
        }
        world = new ClientWorld(previous.chunkRadius(), dimension, previous);
        return world;
    }

    /** Replace just the local player, keeping the level and loaded chunks. */
    public LocalPlayer respawn() {
        return currentWorld().respawn();
    }

    /** Run mod ticks. Frame end is separate because a frame can have zero or more ticks. */
    public void tick(int count) {
        for (int i = 0; i < count; i++) {
            ClientTicks.run();
        }
    }

    public void endFrame() {
        Events.MainLoopFrameEnd.trigger();
    }

    /**
     * Process one decoded packet on the client thread with mod hooks. The packet's handler
     * must work with the minimal client, e.g. block updates work but opening screens doesn't.
     */
    public void receive(Packet<? super ClientPacketListener> packet) {
        // 1.21.1: no PacketProcessor
        Events.BeforeProcessQueuedPackets.trigger();
        PacketUtils.receive(currentWorld().listener(), List.of(packet));
        Events.AfterProcessQueuedPackets.trigger();
    }

    /** Mirror Minecraft.disconnect without the renderer, HUD and screen transitions. */
    public void disconnect() {
        if (world == null) {
            return;
        }
        world.closeConnection();
        Events.ClientPlayerLoggingOut.trigger();
        mc.gameMode = null;
        Events.LevelUnload.trigger();
        mc.level = null;
        mc.player = null;
        world = null;
    }

    @Override
    public void close() {
        disconnect();
    }

    private ClientWorld currentWorld() {
        if (world == null) {
            throw new IllegalStateException("No world loaded");
        }
        return world;
    }
}