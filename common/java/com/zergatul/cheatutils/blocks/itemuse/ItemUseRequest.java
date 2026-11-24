package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * What module wants to do at block position. Doesn't depend on aim mode or current rotation.
 */
@NullMarked
public sealed interface ItemUseRequest {

    ItemSource item();

    /**
     * Place block into replaceable position, clicking on a neighbor
     * @param state block state we want to get, {@code null} when unknown (script provides only item and constraints).
     *              Used for checks like entities obstructing placement, not for simulating placement
     */
    record PlaceBlock(ItemSource item, @Nullable BlockState state, PlacementRequirements requirements) implements ItemUseRequest {

        /** Exact block state is known, for example from schematic */
        public static PlaceBlock of(BlockState state) {
            return new PlaceBlock(ItemSource.block(state.getBlock()), state, PlacementRules.forState(state));
        }
    }

    /** Click on the block itself: bone meal, hoe, flint and steel. Old {@code BlockPlacingMethod.ITEM_USE} */
    record UseOnBlock(ItemSource item) implements ItemUseRequest {}

    /**
     * Break the block, takes multiple ticks unless block breaks instantly
     * @param item tool, kept in main hand while breaking, because changing item resets progress
     */
    record BreakBlock(ItemSource item) implements ItemUseRequest {}
}