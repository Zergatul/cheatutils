package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * One concrete way to perform {@link ItemUseRequest}, produced by {@link ItemUsePlanner}
 * @param pos position from request
 * @param clicked block in {@code ServerboundUseItemOnPacket}; supporting block, or {@code pos} itself for air placement
 *                and {@link ItemUseRequest.UseOnBlock}
 * @param area allowed hit locations, its face is clicked face
 * @param rotation {@code null} when rotation doesn't matter for result
 */
@NullMarked
public record ItemUseTarget(BlockPos pos, BlockPos clicked, HitArea area, @Nullable RotationRequirement rotation) {

    /** Hit at the area center, used when aim mode doesn't look at the area */
    public BlockHitResult hit() {
        return new BlockHitResult(area.center(), area.face(), clicked, false);
    }

    public int requiredHoldTicks() {
        return rotation != null ? rotation.requiredHoldTicks() : 0;
    }
}