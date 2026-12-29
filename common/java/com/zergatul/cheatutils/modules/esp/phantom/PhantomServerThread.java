package com.zergatul.cheatutils.modules.esp.phantom;

import com.zergatul.cheatutils.concurrent.BusyCounter;
import com.zergatul.cheatutils.modules.esp.block.BlockPositions;
import com.zergatul.cheatutils.modules.esp.block.PhantomBlockFinder;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/**
 * Owns the phantom server: creates it, keeps its chunks in sync with the requested window, and disposes it.
 * Public methods can be called from any thread, and they never wait for the server.
 */
@NullMarked
public class PhantomServerThread extends Thread {

    private static final long IDLE_NANOS = TimeUnit.MILLISECONDS.toNanos(50);

    private final Logger logger = LogManager.getLogger(PhantomServerThread.class);
    private final LevelStorageSource storageSource;
    private final long seed;
    private final BusyCounter busyCounter = new BusyCounter();

    private volatile boolean stopRequested;
    private volatile State serverState = State.STARTING;
    private volatile @Nullable Window window;
    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private volatile @Nullable PhantomMinecraftServer server;

    // below fields are used only from this thread
    private final PhantomStructureTracker structures = new PhantomStructureTracker();
    private final PhantomContainerTracker containers = new PhantomContainerTracker();
    private final PhantomBlockFinder blocks = PhantomBlockFinder.INSTANCE;
    private final LongOpenHashSet chunks = new LongOpenHashSet();
    private @Nullable ServerLevel level;
    private double averageChunkNanos;

    public PhantomServerThread(LevelStorageSource storageSource, long seed) {
        super("Phantom Server");
        this.storageSource = storageSource;
        this.seed = seed;
        setDaemon(true);
        setPriority(Thread.NORM_PRIORITY - 1);
    }

    public long getSeed() {
        return seed;
    }

    public State getServerState() {
        return stopRequested && serverState != State.FAILED ? State.STOPPING : serverState;
    }

    public Snapshot getSnapshot() {
        return snapshot;
    }

    public double getBusyPercentage() {
        return 100 * busyCounter.getLoad(1);
    }

    /** Chunks that server should have in memory. */
    public void setWindow(Window window) {
        this.window = window;
    }

    /**
     * @param container from the snapshot of the same dimension
     * @param clientRegistries generated items will use these registries
     * @return future that never completes if the server stops before processing this request
     */
    public CompletableFuture<List<ItemStack>> generateLoot(ResourceKey<Level> dimension, PhantomContainer container, RegistryAccess clientRegistries) {
        PhantomMinecraftServer server = this.server;
        if (server == null) {
            return new CompletableFuture<>();
        }
        CompletableFuture<List<ItemStack>> future = server.submit(() -> server.generateLoot(dimension, container, clientRegistries));
        LockSupport.unpark(this);
        return future;
    }

    public void requestStop() {
        stopRequested = true;
        LockSupport.unpark(this);
    }

    public boolean isStopRequested() {
        return stopRequested;
    }

    @Override
    public void run() {
        PhantomMinecraftServer server = null;
        try {
            server = PhantomMinecraftServer.create(storageSource, seed);
            this.server = server;
            serverState = State.RUNNING;
            while (!stopRequested) {
                busyCounter.startLoad();
                boolean hasWork = update(server);
                busyCounter.startWait();
                if (!hasWork) {
                    LockSupport.parkNanos(IDLE_NANOS);
                }
            }
        } catch (Throwable throwable) {
            serverState = State.FAILED;
            Throwable cause = server == null ? null : server.getGenerationFailure();
            logger.error("Phantom server failed", cause == null ? throwable : cause);
        } finally {
            // failed thread is still referenced by the module, it should not keep the server in memory
            snapshot = Snapshot.EMPTY;
            level = null;
            this.server = null;
            blocks.onServerStopped();
            if (server != null) {
                server.dispose();
            }
        }
    }

    /** Loads no more than one chunk, so the server reacts quickly when the window changes. */
    private boolean update(PhantomMinecraftServer server) {
        Window window = this.window;
        if (window == null) {
            return false;
        }

        ServerLevel level = server.getLevel(window.dimension);
        if (this.level != level) {
            releaseChunks(server, LongSet.of());
            this.level = level;
        }

        int queued = 0;
        if (level != null) {
            releaseChunks(server, window.chunks);
            blocks.update(level);
            queued = window.chunks.size() - chunks.size();
            if (queued > 0) {
                loadChunk(server, level, findNearestChunk(window));
                queued--;
            }
        }

        int tasks = server.getPendingTasksCount();
        server.update();
        snapshot = new Snapshot(
                window.dimension,
                chunks.size(),
                queued,
                server.getChunkHoldersCount(),
                tasks,
                averageChunkNanos / 1e6,
                structures.getSnapshot(),
                containers.getSnapshot(),
                blocks.getServerSnapshot());
        return queued > 0;
    }

    private void loadChunk(PhantomMinecraftServer server, ServerLevel level, ChunkPos pos) {
        long start = System.nanoTime();
        ChunkAccess chunk = server.loadChunk(level, pos);
        long elapsed = System.nanoTime() - start;
        averageChunkNanos = averageChunkNanos == 0 ? elapsed : averageChunkNanos * 0.95 + elapsed * 0.05;

        chunks.add(pos.pack());
        structures.onChunkLoaded(level, chunk);
        containers.onChunkLoaded(level, pos, chunks);
        blocks.onChunkLoaded(level, pos, chunks);
    }

    private void releaseChunks(PhantomMinecraftServer server, LongSet keep) {
        boolean released = false;
        for (LongIterator iterator = chunks.iterator(); iterator.hasNext(); ) {
            long key = iterator.nextLong();
            if (!keep.contains(key)) {
                iterator.remove();
                released = true;
                assert level != null;
                ChunkPos pos = ChunkPos.unpack(key);
                server.releaseChunk(level, pos);
                structures.onChunkReleased(pos);
                blocks.onChunkReleased(pos);
            }
        }
        if (released) {
            containers.onChunksReleased(chunks);
        }
    }

    private ChunkPos findNearestChunk(Window window) {
        long nearest = ChunkPos.INVALID_CHUNK_POS;
        long minDistance = Long.MAX_VALUE;
        for (LongIterator iterator = window.chunks.iterator(); iterator.hasNext(); ) {
            long key = iterator.nextLong();
            if (!chunks.contains(key)) {
                long dx = ChunkPos.getX(key) - window.center.x();
                long dz = ChunkPos.getZ(key) - window.center.z();
                long distance = dx * dx + dz * dz;
                if (distance < minDistance) {
                    minDistance = distance;
                    nearest = key;
                }
            }
        }
        return ChunkPos.unpack(nearest);
    }

    public enum State {
        STARTING,
        RUNNING,
        STOPPING,
        FAILED
    }

    /** Set should not be modified after creation. */
    public record Window(ResourceKey<Level> dimension, LongSet chunks, ChunkPos center) {}

    /**
     * @param chunks loaded chunks from the window
     * @param queued chunks from the window waiting for generation
     * @param holders all chunks that server keeps in memory, including partially generated neighbors
     * @param tasks server tasks executed during the last update
     */
    public record Snapshot(
            @Nullable ResourceKey<Level> dimension,
            int chunks,
            int queued,
            int holders,
            int tasks,
            double averageChunkMillis,
            List<PhantomStructure> structures,
            Map<BlockPos, PhantomContainer> containers,
            Map<Block, BlockPositions> blocks
    ) {
        private static final Snapshot EMPTY = new Snapshot(null, 0, 0, 0, 0, 0, List.of(), Map.of(), Map.of());
    }
}