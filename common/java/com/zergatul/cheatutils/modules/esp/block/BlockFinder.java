package com.zergatul.cheatutils.modules.esp.block;

import com.zergatul.cheatutils.common.events.BlockUpdateEvent;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.controllers.SnapshotChunk;
import com.zergatul.cheatutils.controllers.chunks.BlackListTaskGroup;
import com.zergatul.cheatutils.controllers.chunks.ChunkScanTaskGroup;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.*;

@NullMarked
public class BlockFinder {

    public static final BlockFinder INSTANCE = new BlockFinder();

    // Only the block scanner writes. Each publication replaces the entire view
    // atomically, sharing unchanged rows, chunks and sections with earlier views.
    private volatile Map<Block, BlockPositions> snapshot = Map.of();
    private final LongOpenHashSet blackList = new LongOpenHashSet(); // block scanner only

    private BlockFinder() {}

    public Map<Block, BlockPositions> getSnapshot() {
        return snapshot;
    }

    public void trackBlocks(Set<Block> blocks) {
        BlockEventsProcessor.INSTANCE.getExecutor().execute(() -> {
            Map<Block, BlockPositions> next = new IdentityHashMap<>();
            List<Block> added = new ArrayList<>();
            for (Block block : blocks) {
                BlockPositions positions = snapshot.get(block);
                if (positions == null) {
                    added.add(block);
                    positions = BlockPositions.EMPTY;
                }
                next.put(block, positions);
            }
            snapshot = Map.copyOf(next);
            if (!added.isEmpty()) {
                BlockEventsProcessor.INSTANCE.requestScan(added);
            }
        });
    }

    public void rescan() {
        BlockEventsProcessor.INSTANCE.getExecutor().execute(() -> {
            clearPositions();
            BlockEventsProcessor.INSTANCE.requestFullScan();
        });
    }

    public void addBlackList(BlockPos pos) {
        BlockEventsProcessor.INSTANCE.addBlackList(pos);
    }

    public void clearBlackList() {
        BlockEventsProcessor.INSTANCE.clearBlackList();
    }

    // Remaining methods run on BlockEventsProcessor's single worker.
    public void clearPositions() {
        Map<Block, BlockPositions> next = new IdentityHashMap<>(snapshot);
        next.replaceAll((block, positions) -> BlockPositions.EMPTY);
        snapshot = Map.copyOf(next);
    }

    public void processBlackList(BlackListTaskGroup group) {
        if (group.clear) {
            blackList.clear();
        }

        Map<ChunkPos, LongArrayList> chunks = new HashMap<>();
        for (LongIterator iterator = group.positions.iterator(); iterator.hasNext(); ) {
            long pos = iterator.nextLong();
            if (blackList.add(pos)) {
                ChunkPos chunkPos = new ChunkPos(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
                chunks.computeIfAbsent(chunkPos, _ -> new LongArrayList()).add(pos);
            }
        }
        if (chunks.isEmpty()) {
            return;
        }

        Map<Block, BlockPositions> next = new IdentityHashMap<>(snapshot);
        next.replaceAll((_, positions) -> {
            for (Map.Entry<ChunkPos, LongArrayList> entry : chunks.entrySet()) {
                BlockPositions.Editor editor = positions.new Editor(entry.getKey().x(), entry.getKey().z(), false);
                LongArrayList removed = entry.getValue();
                for (int i = 0; i < removed.size(); i++) {
                    long pos = removed.getLong(i);
                    editor.set(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos), false);
                }
                positions = editor.build();
            }
            return positions;
        });
        snapshot = Map.copyOf(next);
    }

    public void onChunkUnloaded(ChunkPos pos) {
        if (snapshot.isEmpty()) {
            return;
        }
        Map<Block, BlockPositions> next = new IdentityHashMap<>(snapshot);
        next.replaceAll((block, positions) -> positions.withoutChunk(pos.x(), pos.z()));
        snapshot = Map.copyOf(next);
    }

    public void processChunk(ChunkScanTaskGroup group, @Nullable SnapshotChunk chunk) {
        if (snapshot.isEmpty()) {
            return;
        }

        // A targeted scan and incremental updates can share a batch. Only reset
        // the scanned types. The others must retain all their unchanged positions.
        Map<Block, BlockPositions.Editor> scans = new IdentityHashMap<>();
        if (chunk != null) {
            Collection<Block> blocks = group.scanAllConfigs ? snapshot.keySet() : Objects.requireNonNull(group.queuedBlocksForScan);
            for (Block block : blocks) {
                BlockPositions positions = snapshot.get(block);
                if (positions != null) {
                    scans.put(block, positions.new Editor(group.pos.x(), group.pos.z(), true));
                }
            }
            if (!scans.isEmpty()) {
                scanChunk(chunk, scans);
            }
        }

        Map<Block, BlockPositions> next = new IdentityHashMap<>(snapshot);
        for (Map.Entry<Block, BlockPositions> entry : next.entrySet()) {
            Block block = entry.getKey();
            BlockPositions.Editor editor = scans.get(block);
            if (group.queuedBlockUpdates != null) {
                if (editor == null) {
                    editor = entry.getValue().new Editor(group.pos.x(), group.pos.z(), false);
                }
                for (BlockUpdateEvent event : group.queuedBlockUpdates) {
                    BlockPos pos = event.pos();
                    BlockState state = event.state();
                    boolean present = state.getBlock() == block && !state.isAir() && !blackList.contains(pos.asLong());
                    editor.set(pos.getX(), pos.getY(), pos.getZ(), present);
                }
            }
            if (editor != null) {
                entry.setValue(editor.build());
            }
        }
        snapshot = Map.copyOf(next);
    }

    private void scanChunk(SnapshotChunk chunk, Map<Block, BlockPositions.Editor> scans) {
        int minY = chunk.getMinY();
        int xc = chunk.getPos().x() << 4;
        int zc = chunk.getPos().z() << 4;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = minY + chunk.getHeight(x, z);
                for (int y = minY; y < height; y++) {
                    BlockState state = chunk.getBlockState(x, y, z);
                    if (state.isAir()) {
                        continue;
                    }
                    BlockPositions.Editor editor = scans.get(state.getBlock());
                    if (editor != null && !blackList.contains(BlockPos.asLong(xc | x, y, zc | z))) {
                        editor.set(x, y, z, true);
                    }
                }
            }
        }
    }
}