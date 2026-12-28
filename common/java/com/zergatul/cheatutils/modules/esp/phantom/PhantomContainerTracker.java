package com.zergatul.cheatutils.modules.esp.phantom;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.NullMarked;

import java.util.HashMap;
import java.util.Map;

/**
 * Chests and barrels with predictable loot. Used only from the phantom server thread.
 */
@NullMarked
class PhantomContainerTracker {

    private final Map<BlockPos, PhantomContainer> containers = new HashMap<>();
    private Map<BlockPos, PhantomContainer> snapshot = Map.of();
    private boolean changed;

    /** @param loadedChunks should already include the new chunk */
    public void onChunkLoaded(ServerLevel level, ChunkPos pos, LongSet loadedChunks) {
        // some features, for example dungeons, also place chests in the neighbor chunks
        ChunkPos.rangeClosed(pos, 1)
                .filter(neighbor -> loadedChunks.contains(neighbor.pack()))
                .forEach(neighbor -> scan(level.getChunk(neighbor.x(), neighbor.z(), ChunkStatus.FEATURES)));
    }

    public void onChunksReleased(LongSet loadedChunks) {
        // When the player returns, released chunk generates its features again, but the neighbors can still be in memory
        // with the blocks from the first time, and this changes the result. So we keep what we found at the first time
        // until all chunks that can be affected are released.
        changed |= containers.keySet().removeIf(pos ->
                ChunkPos.rangeClosed(ChunkPos.containing(pos), 2).noneMatch(neighbor -> loadedChunks.contains(neighbor.pack())));
    }

    public Map<BlockPos, PhantomContainer> getSnapshot() {
        if (changed) {
            changed = false;
            snapshot = Map.copyOf(containers);
        }
        return snapshot;
    }

    private void scan(ChunkAccess chunk) {
        for (BlockPos pos : chunk.getBlockEntitiesPos()) {
            if (containers.containsKey(pos)) {
                continue;
            }
            if (chunk.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container && container.getContainerSize() == PhantomContainer.SIZE) {
                ResourceKey<LootTable> lootTable = container.getLootTable();
                long seed = container.getLootTableSeed();
                // zero means that vanilla uses random seed when the container is opened
                if (lootTable != null && seed != 0) {
                    BlockPos key = pos.immutable();
                    containers.put(key, new PhantomContainer(key, container.getType(), lootTable, seed));
                    changed = true;
                }
            }
        }
    }
}