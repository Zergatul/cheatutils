package com.zergatul.cheatutils.configs.utility;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

/**
 * Unified config to control how different modules handle interactions
 * @param aimMode
 * @param rangeMode
 * @param staticRange Applied when rangeMode=STATIC
 * @param rangeThreshold Applied when rangeMode=THRESHOLD
 * @param xRotSpeed In angles per second, applied when aimMode is CONTINUOUS_AUTO
 * @param yRotSpeed In angles per second, applied when aimMode is CONTINUOUS_AUTO
 * @param silentRotation When aimMode is CONTINUOUS_AUTO, decides if rotation is happening in background
 * @param requiresLineOfSight
 * @param limitDeltaRotation Don't perform automatic rotation if rotation target is too far; don't attack if target entity is too far from crosshair
 * @param xRotDelta Maximum angles allowed to X rotate, target must be within this angle, recalculated every tick
 * @param yRotDelta Maximum angles allowed to Y rotate, target must be within this angle, recalculated every tick
 */
public record InteractionConfig(
    AimMode aimMode,
    RangeMode rangeMode,
    double staticRange,
    double rangeThreshold,
    double xRotSpeed,
    double yRotSpeed,
    boolean silentRotation,
    boolean requiresLineOfSight,
    boolean limitDeltaRotation,
    double xRotDelta,
    double yRotDelta
) implements ImmutableConfig {

    public InteractionConfig {
        if (aimMode == null) {
            aimMode = AimMode.NONE;
        }
        if (rangeMode == null) {
            rangeMode = RangeMode.VANILLA;
        }
        staticRange = MathUtils.clamp(staticRange, 0, 10);
        rangeThreshold = MathUtils.clamp(rangeThreshold, -10, 10);
        xRotSpeed = MathUtils.clamp(xRotSpeed, 1, 7200);
        yRotSpeed = MathUtils.clamp(yRotSpeed, 1, 7200);

        // even though xRotDelta=0 or yRotDelta=0 seems valid,
        // our DeltaRotationCalculator is not precise enough to handle exactly zero delta angles
        // because of this the lowest value we allow is 1
        xRotDelta = MathUtils.clamp(xRotDelta, 1, 180);
        yRotDelta = MathUtils.clamp(yRotDelta, 1, 180);
    }

    public static InteractionConfig defaults() {
        return new Builder()
                .aimMode(AimMode.NONE)
                .rangeMode(RangeMode.VANILLA)
                .staticRange(5)
                .rangeThreshold(2)
                .xRotSpeed(720)
                .yRotSpeed(720)
                .silentRotation(true)
                .requiresLineOfSight(false)
                .limitDeltaRotation(false)
                .xRotDelta(90)
                .yRotDelta(90)
                .build();
    }

    // <generated-code>

    public InteractionConfig withAimMode(AimMode aimMode) {
        return Builder.from(this).aimMode(aimMode).build();
    }

    public InteractionConfig withRangeMode(RangeMode rangeMode) {
        return Builder.from(this).rangeMode(rangeMode).build();
    }

    public InteractionConfig withStaticRange(double staticRange) {
        return Builder.from(this).staticRange(staticRange).build();
    }

    public InteractionConfig withRangeThreshold(double rangeThreshold) {
        return Builder.from(this).rangeThreshold(rangeThreshold).build();
    }

    public InteractionConfig withXRotSpeed(double xRotSpeed) {
        return Builder.from(this).xRotSpeed(xRotSpeed).build();
    }

    public InteractionConfig withYRotSpeed(double yRotSpeed) {
        return Builder.from(this).yRotSpeed(yRotSpeed).build();
    }

    public InteractionConfig withSilentRotation(boolean silentRotation) {
        return Builder.from(this).silentRotation(silentRotation).build();
    }

    public InteractionConfig withRequiresLineOfSight(boolean requiresLineOfSight) {
        return Builder.from(this).requiresLineOfSight(requiresLineOfSight).build();
    }

    public InteractionConfig withLimitDeltaRotation(boolean limitDeltaRotation) {
        return Builder.from(this).limitDeltaRotation(limitDeltaRotation).build();
    }

    public InteractionConfig withXRotDelta(double xRotDelta) {
        return Builder.from(this).xRotDelta(xRotDelta).build();
    }

    public InteractionConfig withYRotDelta(double yRotDelta) {
        return Builder.from(this).yRotDelta(yRotDelta).build();
    }

    public static class Builder {

        private AimMode aimMode;
        private RangeMode rangeMode;
        private double staticRange;
        private double rangeThreshold;
        private double xRotSpeed;
        private double yRotSpeed;
        private boolean silentRotation;
        private boolean requiresLineOfSight;
        private boolean limitDeltaRotation;
        private double xRotDelta;
        private double yRotDelta;

        private Builder() {}

        public static Builder from(InteractionConfig config) {
            return new Builder()
                    .aimMode(config.aimMode)
                    .rangeMode(config.rangeMode)
                    .staticRange(config.staticRange)
                    .rangeThreshold(config.rangeThreshold)
                    .xRotSpeed(config.xRotSpeed)
                    .yRotSpeed(config.yRotSpeed)
                    .silentRotation(config.silentRotation)
                    .requiresLineOfSight(config.requiresLineOfSight)
                    .limitDeltaRotation(config.limitDeltaRotation)
                    .xRotDelta(config.xRotDelta)
                    .yRotDelta(config.yRotDelta);
        }

        public Builder aimMode(AimMode aimMode) {
            this.aimMode = aimMode;
            return this;
        }

        public Builder rangeMode(RangeMode rangeMode) {
            this.rangeMode = rangeMode;
            return this;
        }

        public Builder staticRange(double staticRange) {
            this.staticRange = staticRange;
            return this;
        }

        public Builder rangeThreshold(double rangeThreshold) {
            this.rangeThreshold = rangeThreshold;
            return this;
        }

        public Builder xRotSpeed(double xRotSpeed) {
            this.xRotSpeed = xRotSpeed;
            return this;
        }

        public Builder yRotSpeed(double yRotSpeed) {
            this.yRotSpeed = yRotSpeed;
            return this;
        }

        public Builder silentRotation(boolean silentRotation) {
            this.silentRotation = silentRotation;
            return this;
        }

        public Builder requiresLineOfSight(boolean requiresLineOfSight) {
            this.requiresLineOfSight = requiresLineOfSight;
            return this;
        }

        public Builder limitDeltaRotation(boolean limitDeltaRotation) {
            this.limitDeltaRotation = limitDeltaRotation;
            return this;
        }

        public Builder xRotDelta(double xRotDelta) {
            this.xRotDelta = xRotDelta;
            return this;
        }

        public Builder yRotDelta(double yRotDelta) {
            this.yRotDelta = yRotDelta;
            return this;
        }

        public InteractionConfig build() {
            return new InteractionConfig(aimMode, rangeMode, staticRange, rangeThreshold, xRotSpeed, yRotSpeed, silentRotation, requiresLineOfSight, limitDeltaRotation, xRotDelta, yRotDelta);
        }
    }

    // </generated-code>
}