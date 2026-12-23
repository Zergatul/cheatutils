package com.zergatul.cheatutils.modules.esp.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Set;

@NullMarked
public interface BlockPositionSource {

    /** Replaces the previous set of blocks. Can be called from any thread, positions are updated later. */
    void trackBlocks(Set<Block> blocks);

    /** Returns null when the block is not tracked, or the source is not available. Set can be modified while you iterate over it. */
    @Nullable Set<BlockPos> getPositions(Block block);

    void rescan();

    /** Removes the position, and prevents adding it later. */
    void addBlackList(BlockPos pos);

    /** Doesn't restore removed positions until the next scan. */
    void clearBlackList();
}