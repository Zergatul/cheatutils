package com.zergatul.cheatutils.gametest.framework;

import com.zergatul.cheatutils.gametest.mixins.ClientLevelLightAccessor;
import com.zergatul.cheatutils.gametest.mixins.LevelRendererAccessor;
import com.zergatul.cheatutils.gametest.mixins.RenderChunkInfoAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;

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
        return mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    /** Call it inside runOnServer or computeOnServer. */
    public ServerLevel getServerLevel() {
        return getServerPlayer().serverLevel();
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
                int x = center.x + dx;
                int z = center.z + dz;
                // the server doesn't send corners of the square
                if (ChunkMap.isChunkInRange(x, z, center.x, center.z, distance) && mc.level.getChunk(x, z, ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean areChunksCompiled() {
        if (!((ClientLevelLightAccessor) mc.level).getLightUpdateQueue_Test().isEmpty() || !mc.levelRenderer.hasRenderedAllChunks()) {
            return false;
        }
        for (RenderChunkInfoAccessor info : ((LevelRendererAccessor) mc.levelRenderer).getVisibleSections_Test()) {
            ChunkRenderDispatcher.RenderChunk chunk = info.getChunk_Test();
            if (chunk.isDirty() || chunk.getCompiledChunk() == ChunkRenderDispatcher.CompiledChunk.UNCOMPILED) {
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