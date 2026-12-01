package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/** Max allowed angle from the crosshair per axis, in degrees */
@NullMarked
public record RotationLimits(double maxXRot, double maxYRot) {

    /** Returns {@code null} when {@code limitAngleFromCrosshair} is disabled */
    public static @Nullable RotationLimits from(InteractionConfig config) {
        return config.limitAngleFromCrosshair() ? new RotationLimits(config.maxXRotFromCrosshair(), config.maxYRotFromCrosshair()) : null;
    }

    public boolean contains(Rotation delta) {
        return Math.abs(delta.xRot()) <= maxXRot && Math.abs(delta.yRot()) <= maxYRot;
    }
}