package com.zergatul.cheatutils.modules.esp.phantom;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.PhantomServerConfig;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.render.InstancedCuboidLineRenderer;
import com.zergatul.cheatutils.web.WebApiRegistry;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Generates the same chunks that client has loaded, using the seed entered by the user.
 */
@NullMarked
public class PhantomServer implements Module {

    public static final PhantomServer INSTANCE = new PhantomServer();

    // same colors as in vanilla structures debug renderer
    private static final int STRUCTURE_COLOR = 0xFFFFFFFF;
    private static final int START_PIECE_COLOR = 0xFF00FF00;
    private static final int PIECE_COLOR = 0xFF0000FF;

    private final SettingHandle<PhantomServerConfig> settings = Settings.get(PhantomServerConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private final PhantomChestLoot chestLoot = new PhantomChestLoot(settings);
    private @Nullable PhantomServerThread server;

    private PhantomServer() {
        Events.ClientTickEnd.add(this::onClientTickEnd);
        Events.ClientPlayerLoggingOut.add(this::stopServer);
        Events.Close.add(this::stopServer);
        Events.AfterRenderWorld.add(this::onRenderWorld);
        Events.PostRenderGui.add(chestLoot::onPostRenderGui);

        WebApiRegistry.INSTANCE.register("phantom-server", settings, PhantomServerConfig.class);
    }

    public SettingHandle<PhantomServerConfig> getSettings() {
        return settings;
    }

    /** Client thread. Returns null when the server is not running. */
    public @Nullable PhantomServerThread getServer() {
        return server;
    }

    /** Client thread. Returns null when there is no data for the current level. */
    public PhantomServerThread.@Nullable Snapshot getCurrentSnapshot() {
        if (server == null || server.isStopRequested() || mc.level == null) {
            return null;
        }
        PhantomServerThread.Snapshot snapshot = server.getSnapshot();
        return snapshot.dimension() == mc.level.dimension() ? snapshot : null;
    }

    private void onClientTickEnd() {
        updateServer();

        if (server != null && mc.level != null && mc.player != null) {
            server.setWindow(new PhantomServerThread.Window(mc.level.dimension(), getClientChunks(mc.level), mc.player.chunkPosition()));
        }

        chestLoot.onClientTickEnd(server);
    }

    private void stopServer() {
        if (server != null) {
            server.requestStop();
        }
    }

    private void updateServer() {
        PhantomServerConfig config = settings.get();
        // Server uses block and item tags from the client, and they are available only while we are in the world
        OptionalLong seed = config.enabled() && mc.level != null ? WorldOptions.parseSeed(config.seed()) : OptionalLong.empty();

        if (server != null) {
            if (seed.isEmpty() || seed.getAsLong() != server.getSeed()) {
                server.requestStop();
            }
            // Failed server stays here, otherwise we would restart it every tick
            if (server.isStopRequested() && !server.isAlive()) {
                server = null;
            }
        }

        // Never run 2 servers at the same time, new one starts when the previous one is stopped
        if (server == null && seed.isPresent()) {
            server = new PhantomServerThread(mc.getLevelSource(), seed.getAsLong());
            server.start();
        }
    }

    private static LongOpenHashSet getClientChunks(ClientLevel level) {
        AtomicReferenceArray<LevelChunk> chunks = BlockEventsProcessor.INSTANCE.getRawChunks();
        LongOpenHashSet positions = new LongOpenHashSet();
        for (int i = 0; i < chunks.length(); i++) {
            LevelChunk chunk = chunks.get(i);
            // after long distance teleport array contains old chunks, which are no longer accessible
            if (chunk != null && level.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z()) == chunk) {
                positions.add(chunk.getPos().pack());
            }
        }
        return positions;
    }

    private void onRenderWorld(RenderWorldLastEvent event) {
        if (!EspGlobal.enabled || !settings.get().showStructures()) {
            return;
        }

        PhantomServerThread.Snapshot snapshot = getCurrentSnapshot();
        if (snapshot == null) {
            return;
        }

        InstancedCuboidLineRenderer renderer = InstancedCuboidLineRenderer.getInstance();
        renderer.begin();
        Vec3 camera = event.getCameraPos();
        for (PhantomStructure structure : snapshot.structures()) {
            for (int i = 0; i < structure.pieces().size(); i++) {
                renderBox(renderer, camera, structure.pieces().get(i), i == 0 ? START_PIECE_COLOR : PIECE_COLOR, 1);
            }
            renderBox(renderer, camera, structure.box(), STRUCTURE_COLOR, 2);
        }
        renderer.end(event.getMvp());
    }

    private static void renderBox(InstancedCuboidLineRenderer renderer, Vec3 camera, AABB box, int color, float width) {
        renderer.cuboid(
                (float) (box.minX - camera.x), (float) (box.minY - camera.y), (float) (box.minZ - camera.z),
                (float) (box.maxX - camera.x), (float) (box.maxY - camera.y), (float) (box.maxZ - camera.z),
                color, width);
    }
}