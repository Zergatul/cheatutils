package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Module side of {@link com.zergatul.cheatutils.calculators.ItemUseCalculator}. Schematica reads schematic,
 * Block Automation runs user script. Called during scan, and again every tick for position calculator is working on,
 * so module can change its mind.
 */
@NullMarked
@FunctionalInterface
public interface ItemUseRequestProvider {

    /** @return {@code null} when nothing to do at this position */
    @Nullable ItemUseRequest get(BlockPos pos);
}