package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.utils.MathUtils;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.util.Mth;
import org.jspecify.annotations.NullMarked;

/**
 * Rotation math for continuous aiming, where rotation changes by a limited angle per tick
 */
@NullMarked
public final class RotationStep {

    private RotationStep() {}

    /**
     * Moves {@code from} towards {@code to}, each axis changes by at most its step. yRot moves the shortest way.
     * @return exactly {@code to} if it is reachable within one step
     */
    public static Rotation step(Rotation from, Rotation to, double maxXRotStep, double maxYRotStep) {
        double deltaXRot = to.xRot() - from.xRot();
        double deltaYRot = Mth.wrapDegrees((double) to.yRot() - from.yRot());
        if (Math.abs(deltaXRot) <= maxXRotStep && Math.abs(deltaYRot) <= maxYRotStep) {
            return to;
        }

        return new Rotation(
                (float) (from.xRot() + MathUtils.clamp(deltaXRot, -maxXRotStep, maxXRotStep)),
                (float) (from.yRot() + MathUtils.clamp(deltaYRot, -maxYRotStep, maxYRotStep)));
    }

    /**
     * Moves {@code from} towards {@code to} like {@link #step}, but each axis step is increased by how much {@code to}
     * moved since {@code previousTo} on that axis. Used for returning to rotation controlled by the player: the gap
     * closes with regular step, while the player's own movement is followed without limits. If {@code from} is
     * {@code previousTo}, the result is exactly {@code to}.
     */
    public static Rotation follow(Rotation from, Rotation to, Rotation previousTo, double maxXRotStep, double maxYRotStep) {
        double movedXRot = Math.abs((double) to.xRot() - previousTo.xRot());
        double movedYRot = Math.abs(Mth.wrapDegrees((double) to.yRot() - previousTo.yRot()));
        return step(from, to, maxXRotStep + movedXRot, maxYRotStep + movedYRot);
    }

    /**
     * Client yRot is not wrapped, it accumulates full turns. Moves yRot by full turns, so it is within 180 degrees of
     * {@code reference} yRot. Without this, server could see 360 degrees rotation when switching between fake and
     * client rotation.
     */
    public static Rotation sameTurn(Rotation rotation, Rotation reference) {
        float yRot = (float) (reference.yRot() + Mth.wrapDegrees((double) rotation.yRot() - reference.yRot()));
        return yRot == rotation.yRot() ? rotation : new Rotation(rotation.xRot(), yRot);
    }

    /** Difference between rotations, with wrapped yRot */
    public static Rotation delta(Rotation from, Rotation to) {
        return new Rotation(to.xRot() - from.xRot(), Mth.wrapDegrees(to.yRot() - from.yRot()));
    }
}