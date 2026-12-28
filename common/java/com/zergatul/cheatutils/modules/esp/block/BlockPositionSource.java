package com.zergatul.cheatutils.modules.esp.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.NullMarked;

import java.util.Map;
import java.util.Set;

@NullMarked
public interface BlockPositionSource {

    /** Replaces the previous set of blocks. Can be called from any thread, positions are updated later. */
    void trackBlocks(Set<Block> blocks);

    /** Immutable view for the current dimension, empty when the source is unavailable. */
    Map<Block, BlockPositions> getSnapshot();

    void rescan();

    /** Queues removal and prevents rediscovery until the blacklist is cleared. */
    void addBlackList(BlockPos pos);

    /** Doesn't restore removed positions until the next scan. */
    void clearBlackList();
}