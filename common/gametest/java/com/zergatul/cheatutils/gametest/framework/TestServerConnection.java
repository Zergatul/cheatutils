package com.zergatul.cheatutils.gametest.framework;

import com.zergatul.cheatutils.gametest.mixins.ClientLevelLightAccessor;
import com.zergatul.cheatutils.gametest.mixins.SectionBufferBuilderPoolAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class TestServerConnection {

    private static final int CHUNKS_TIMEOUT = 1200;
    private static final int STABLE_FRAMES = 5;

    private final Minecraft mc;
    private final GameLoop loop;
    private final TestServerContext server;

    TestServerConnection(Minecraft mc, GameLoop loop, TestServerContext server) {
        this.mc = mc;
        this.loop = loop;
        this.server = server;
    }

    /** Call it inside runOnServer or computeOnServer. */
    public ServerPlayer getServerPlayer() {
        assertServerThread();
        // the only one: other players cannot join the test world
        return mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
    }

    /** Call it inside runOnServer or computeOnServer. */
    public ServerLevel getServerLevel() {
        return getServerPlayer().level();
    }

    /**
     * Waits until the server handles everything sent by the client. Takes one tick. Not needed after methods which
     * already run ticks, such as pressKey: packets sent in a tick are handled by the server in the same tick.
     */
    public void waitForServerboundPackets() {
        loop.tick();
    }

    /** Waits until the client handles everything sent by the server, including changes made by runOnServer. Takes one tick. */
    public void waitForClientboundPackets() {
        loop.tick();
        loop.frame();
    }

    /** Waits until all chunks around the player are loaded and visible part of them is compiled. */
    public void waitForChunksRender() {
        int[] stable = new int[1];
        loop.waitForAsync(() -> {
            // sections are discovered asynchronously, a single frame with nothing to do is not enough
            stable[0] = areChunksLoaded() && areChunksCompiled() ? stable[0] + 1 : 0;
            return stable[0] >= STABLE_FRAMES;
        }, CHUNKS_TIMEOUT);
    }

    private boolean areChunksLoaded() {
        int distance = mc.options.getEffectiveRenderDistance();
        ChunkPos center = mc.player.chunkPosition();
        for (int dx = -distance; dx <= distance; dx++) {
            for (int dz = -distance; dz <= distance; dz++) {
                if (mc.level.getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean areChunksCompiled() {
        if (!((ClientLevelLightAccessor) mc.level).getLightUpdateQueue_Test().isEmpty() || !mc.levelRenderer.hasRenderedAllSections()) {
            return false;
        }
        // In 26.3 the queue can be empty while workers are still compiling. Each active worker holds a buffer.
        var pool = (SectionBufferBuilderPoolAccessor) mc.gameRenderer.renderBuffers().sectionBufferPool();
        if (pool.getFreeBuffers_Test().remainingCapacity() != 0) {
            return false;
        }
        for (SectionRenderDispatcher.RenderSection section : mc.levelRenderer.visibleSections()) {
            if (section.sectionMesh.get() == CompiledSectionMesh.UNCOMPILED) {
                return false;
            }
        }
        return true;
    }

    private void assertServerThread() {
        if (mc.getSingleplayerServer() == null || !mc.getSingleplayerServer().isSameThread()) {
            throw new IllegalStateException("Call it inside runOnServer or computeOnServer");
        }
    }
}