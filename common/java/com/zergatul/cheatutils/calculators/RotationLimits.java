package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/** Max allowed rotation delta per axis, in degrees */
@NullMarked
public record RotationLimits(double xRotDelta, double yRotDelta) {

    /** Returns {@code null} when {@code limitDeltaRotation} is disabled */
    public static @Nullable RotationLimits from(InteractionConfig config) {
        return config.limitDeltaRotation() ? new RotationLimits(config.xRotDelta(), config.yRotDelta()) : null;
    }

    public boolean contains(Rotation delta) {
        return Math.abs(delta.xRot()) <= xRotDelta && Math.abs(delta.yRot()) <= yRotDelta;
    }
}