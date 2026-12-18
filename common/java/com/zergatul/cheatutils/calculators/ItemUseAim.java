package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * What aim mode does with {@link com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget} in the current tick.
 * Calculating it must not have side effects, it is also used to compare candidates during scan.
 */
@NullMarked
public sealed interface ItemUseAim {

    Impossible IMPOSSIBLE = new Impossible();

    /** Target can't be used with this aim mode, for example it is too far from crosshair */
    record Impossible() implements ItemUseAim {}

    /** Rotation moves towards target, item can't be used in this tick */
    record Aiming(Rotation rotation) implements ItemUseAim {}

    /**
     * Rotation server receives in this tick satisfies target. Item is used when rotation was also on target
     * for {@code ItemUseCalculator.getRequiredTicks} previous ticks.
     * @param rotation {@code null} when client rotation already satisfies target. Calculator still reserves client
     *                 rotation when target has rotation requirement, so another module doesn't change it
     * @param hit sent in {@code ServerboundUseItemOnPacket}
     */
    record OnTarget(@Nullable Rotation rotation, BlockHitResult hit) implements ItemUseAim {}
}