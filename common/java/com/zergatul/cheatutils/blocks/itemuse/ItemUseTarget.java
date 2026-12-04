package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * One concrete way to perform {@link ItemUseRequest}, produced by {@link ItemUsePlanner}
 * @param pos position from request
 * @param hit sent in {@code ServerboundUseItemOnPacket}; {@code hit.getBlockPos()} is supporting block,
 *            or {@code pos} itself for air placement and {@link ItemUseRequest.UseOnBlock}
 * @param rotation {@code null} when rotation doesn't matter for result
 */
@NullMarked
public record ItemUseTarget(BlockPos pos, BlockHitResult hit, @Nullable RotationRequirement rotation) {

    public int requiredHoldTicks() {
        return rotation != null ? rotation.requiredHoldTicks() : 0;
    }
}