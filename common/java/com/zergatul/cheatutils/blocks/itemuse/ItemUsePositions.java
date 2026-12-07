package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.NullMarked;

/**
 * Positions for {@link com.zergatul.cheatutils.calculators.ItemUseCalculator} in module's preference order, used
 * instead of scanning nearby positions nearest first. Calculator takes the first position it can work on, even when
 * later position could be used right away, so module decides which position is better. Requests for positions still
 * come from {@link ItemUseRequestProvider}.
 */
@NullMarked
@FunctionalInterface
public interface ItemUsePositions {

    /** Called once per tick, when calculator doesn't continue with its current position */
    Iterable<BlockPos> get();
}