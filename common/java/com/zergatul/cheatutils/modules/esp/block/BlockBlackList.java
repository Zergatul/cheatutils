package com.zergatul.cheatutils.modules.esp.block;

import com.zergatul.cheatutils.controllers.chunks.BlackListTaskGroup;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

// Each source owns its blacklist and applies changes on its own scanner thread.
final class BlockBlackList {

    private final LongOpenHashSet blackList = new LongOpenHashSet();

    boolean contains(long position) {
        return blackList.contains(position);
    }

    Map<Block, BlockPositions> apply(BlackListTaskGroup group, Map<Block, BlockPositions> snapshot) {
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
            return snapshot;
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
        return Map.copyOf(next);
    }
}