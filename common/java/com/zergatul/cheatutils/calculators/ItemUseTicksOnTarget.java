package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Item use counterpart of {@link TicksOnTarget}. Counts consecutive ticks when rotation sent to the server was on the
 * same item use target. Targets are compared by value: placed position, clicked block, clicked face and rotation
 * requirement. Exact hit location is ignored, it may move a bit while aiming at the same face.
 * <p>
 * Rotation requirement is part of the key, so when provider changes requested orientation for the same position
 * (for example script switches piston from east to north), ticks spent on the old orientation don't count.
 */
@NullMarked
public final class ItemUseTicksOnTarget {

    private @Nullable Key key;
    private int ticks;

    /**
     * Should be called every tick, including ticks when item use is not allowed
     * @param hit target rotation sent in the current tick is on, {@code null} if none
     * @return number of consecutive previous ticks the same target was hit
     */
    public int update(@Nullable ItemUseTarget hit) {
        Key current = hit != null ? new Key(hit) : null;
        int previous = current != null && current.equals(key) ? ticks : 0;
        key = current;
        ticks = current != null ? previous + 1 : 0;
        return previous;
    }

    private record Key(BlockPos pos, BlockPos clicked, Direction face, @Nullable RotationRequirement rotation) {
        Key(ItemUseTarget target) {
            this(target.pos(), target.hit().getBlockPos(), target.hit().getDirection(), target.rotation());
        }
    }
}