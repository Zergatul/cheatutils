package com.zergatul.cheatutils.modules.esp.block;

import com.zergatul.cheatutils.controllers.chunks.BlackListTaskGroup;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Original generated blocks, independent of the changes and replacements sent by the real server. */
@NullMarked
public class PhantomBlockFinder implements BlockPositionSource {

    public static final PhantomBlockFinder INSTANCE = new PhantomBlockFinder();

    private volatile Set<Block> trackedBlocks = Set.of();
    private boolean rescanRequested;
    private @Nullable BlackListTaskGroup pending;

    // Only the phantom thread writes these. Publish positions together with the dimension in the server snapshot.
    private final BlockBlackList blackList = new BlockBlackList();
    private final LongOpenHashSet completeChunks = new LongOpenHashSet();
    private Map<Block, BlockPositions> positions = Map.of();

    private PhantomBlockFinder() {}

    @Override
    public void trackBlocks(Set<Block> blocks) {
        trackedBlocks = Set.copyOf(blocks);
    }

    @Override
    public Map<Block, BlockPositions> getSnapshot() {
        PhantomServerThread.Snapshot snapshot = PhantomServer.INSTANCE.getCurrentSnapshot();
        return snapshot == null ? Map.of() : snapshot.blocks();
    }

    @Override
    public synchronized void rescan() {
        rescanRequested = true;
    }

    @Override
    public synchronized void addBlackList(BlockPos pos) {
        if (pending == null) {
            pending = new BlackListTaskGroup();
        }
        pending.markAdded(pos.asLong());
    }

    @Override
    public synchronized void clearBlackList() {
        pending = new BlackListTaskGroup();
        pending.markCleared();
    }

    // Remaining methods run on the phantom server thread.
    public Map<Block, BlockPositions> getServerSnapshot() {
        return positions;
    }

    public void update(ServerLevel level) {
        BlackListTaskGroup group;
        boolean rescan;
        synchronized (this) {
            group = pending;
            pending = null;
            rescan = rescanRequested;
            rescanRequested = false;
        }
        if (group != null) {
            positions = blackList.apply(group, positions);
        }

        Set<Block> blocks = trackedBlocks;
        if (!rescan && blocks.equals(positions.keySet())) {
            return;
        }

        Map<Block, BlockPositions> next = new IdentityHashMap<>();
        Set<Block> added = new HashSet<>();
        for (Block block : blocks) {
            BlockPositions existing = rescan ? null : positions.get(block);
            if (existing == null) {
                added.add(block);
                existing = BlockPositions.EMPTY;
            }
            next.put(block, existing);
        }
        if (!added.isEmpty()) {
            completeChunks.forEach(key -> scan(level, ChunkPos.unpack(key), added, next));
        }
        positions = Map.copyOf(next);
    }

    /** Features cross borders, so scan each chunk once all eight neighbors have generated their features. */
    public void onChunkLoaded(ServerLevel level, ChunkPos pos, LongSet loadedChunks) {
        ChunkPos.rangeClosed(pos, 1)
                .filter(chunk -> !completeChunks.contains(chunk.pack()))
                .filter(chunk -> ChunkPos.rangeClosed(chunk, 1).allMatch(neighbor -> loadedChunks.contains(neighbor.pack())))
                .forEach(chunk -> {
                    completeChunks.add(chunk.pack());
                    if (!positions.isEmpty()) {
                        Map<Block, BlockPositions> next = new IdentityHashMap<>(positions);
                        scan(level, chunk, positions.keySet(), next);
                        positions = Map.copyOf(next);
                    }
                });
    }

    public void onChunkReleased(ChunkPos pos) {
        if (completeChunks.remove(pos.pack()) && !positions.isEmpty()) {
            Map<Block, BlockPositions> next = new IdentityHashMap<>(positions);
            next.replaceAll((_, index) -> index.withoutChunk(pos.x(), pos.z()));
            positions = Map.copyOf(next);
        }
    }

    public void onServerStopped() {
        completeChunks.clear();
        positions = Map.of();
    }

    private void scan(ServerLevel level, ChunkPos pos, Set<Block> blocks, Map<Block, BlockPositions> next) {
        Map<Block, BlockPositions.Editor> scans = new IdentityHashMap<>();
        for (Block block : blocks) {
            scans.put(block, next.get(block).new Editor(pos.x(), pos.z(), true));
        }
        Predicate<BlockState> filter = state -> !state.isAir() && scans.containsKey(state.getBlock());
        ChunkAccess chunk = level.getChunk(pos.x(), pos.z(), ChunkStatus.FEATURES);
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(filter)) {
                continue;
            }

            int minY = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        BlockPositions.Editor editor = scans.get(state.getBlock());
                        if (editor != null && !state.isAir() && !blackList.contains(BlockPos.asLong(pos.getMinBlockX() + x, minY + y, pos.getMinBlockZ() + z))) {
                            editor.set(x, minY + y, z, true);
                        }
                    }
                }
            }
        }
        scans.forEach((block, editor) -> next.put(block, editor.build()));
    }
}