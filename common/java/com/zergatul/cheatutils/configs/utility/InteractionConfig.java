package com.zergatul.cheatutils.configs.utility;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

/**
 * Unified config to control how different modules handle interactions
 * @param aimMode
 * @param rangeMode
 * @param staticRange Applied when rangeMode=STATIC
 * @param rangeThreshold Applied when rangeMode=THRESHOLD
 * @param xRotSpeed In angles per second, applied when aimMode is CONTINUOUS_SILENT or CONTINUOUS_VISIBLE
 * @param yRotSpeed In angles per second, applied when aimMode is CONTINUOUS_SILENT or CONTINUOUS_VISIBLE
 * @param requiredTicksOnTarget How many previous ticks rotation sent to the server must hit the target before attack;
 *                              applied when aimMode is CONTINUOUS_SILENT, CONTINUOUS_VISIBLE or MANUAL
 * @param requiresLineOfSight
 * @param limitAngleFromCrosshair Ignore targets too far from crosshair
 * @param maxXRotFromCrosshair Maximum X angle between crosshair and rotation that hits the target
 * @param maxYRotFromCrosshair Maximum Y angle between crosshair and rotation that hits the target
 */
public record InteractionConfig(
    AimMode aimMode,
    RangeMode rangeMode,
    double staticRange,
    double rangeThreshold,
    double xRotSpeed,
    double yRotSpeed,
    int requiredTicksOnTarget,
    boolean requiresLineOfSight,
    boolean limitAngleFromCrosshair,
    double maxXRotFromCrosshair,
    double maxYRotFromCrosshair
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
        requiredTicksOnTarget = MathUtils.clamp(requiredTicksOnTarget, 0, 100);

        // even though zero angles seem valid,
        // our DeltaRotationCalculator is not precise enough to handle exactly zero delta angles
        // because of this the lowest value we allow is 1
        maxXRotFromCrosshair = MathUtils.clamp(maxXRotFromCrosshair, 1, 180);
        maxYRotFromCrosshair = MathUtils.clamp(maxYRotFromCrosshair, 1, 180);
    }

    public static InteractionConfig defaults() {
        return new Builder()
                .aimMode(AimMode.NONE)
                .rangeMode(RangeMode.VANILLA)
                .staticRange(5)
                .rangeThreshold(2)
                .xRotSpeed(720)
                .yRotSpeed(720)
                .requiredTicksOnTarget(0)
                .requiresLineOfSight(false)
                .limitAngleFromCrosshair(false)
                .maxXRotFromCrosshair(90)
                .maxYRotFromCrosshair(90)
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

    public InteractionConfig withRequiredTicksOnTarget(int requiredTicksOnTarget) {
        return Builder.from(this).requiredTicksOnTarget(requiredTicksOnTarget).build();
    }

    public InteractionConfig withRequiresLineOfSight(boolean requiresLineOfSight) {
        return Builder.from(this).requiresLineOfSight(requiresLineOfSight).build();
    }

    public InteractionConfig withLimitAngleFromCrosshair(boolean limitAngleFromCrosshair) {
        return Builder.from(this).limitAngleFromCrosshair(limitAngleFromCrosshair).build();
    }

    public InteractionConfig withMaxXRotFromCrosshair(double maxXRotFromCrosshair) {
        return Builder.from(this).maxXRotFromCrosshair(maxXRotFromCrosshair).build();
    }

    public InteractionConfig withMaxYRotFromCrosshair(double maxYRotFromCrosshair) {
        return Builder.from(this).maxYRotFromCrosshair(maxYRotFromCrosshair).build();
    }

    public static class Builder {

        private AimMode aimMode;
        private RangeMode rangeMode;
        private double staticRange;
        private double rangeThreshold;
        private double xRotSpeed;
        private double yRotSpeed;
        private int requiredTicksOnTarget;
        private boolean requiresLineOfSight;
        private boolean limitAngleFromCrosshair;
        private double maxXRotFromCrosshair;
        private double maxYRotFromCrosshair;

        private Builder() {}

        public static Builder from(InteractionConfig config) {
            return new Builder()
                    .aimMode(config.aimMode)
                    .rangeMode(config.rangeMode)
                    .staticRange(config.staticRange)
                    .rangeThreshold(config.rangeThreshold)
                    .xRotSpeed(config.xRotSpeed)
                    .yRotSpeed(config.yRotSpeed)
                    .requiredTicksOnTarget(config.requiredTicksOnTarget)
                    .requiresLineOfSight(config.requiresLineOfSight)
                    .limitAngleFromCrosshair(config.limitAngleFromCrosshair)
                    .maxXRotFromCrosshair(config.maxXRotFromCrosshair)
                    .maxYRotFromCrosshair(config.maxYRotFromCrosshair);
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

        public Builder requiredTicksOnTarget(int requiredTicksOnTarget) {
            this.requiredTicksOnTarget = requiredTicksOnTarget;
            return this;
        }

        public Builder requiresLineOfSight(boolean requiresLineOfSight) {
            this.requiresLineOfSight = requiresLineOfSight;
            return this;
        }

        public Builder limitAngleFromCrosshair(boolean limitAngleFromCrosshair) {
            this.limitAngleFromCrosshair = limitAngleFromCrosshair;
            return this;
        }

        public Builder maxXRotFromCrosshair(double maxXRotFromCrosshair) {
            this.maxXRotFromCrosshair = maxXRotFromCrosshair;
            return this;
        }

        public Builder maxYRotFromCrosshair(double maxYRotFromCrosshair) {
            this.maxYRotFromCrosshair = maxYRotFromCrosshair;
            return this;
        }

        public InteractionConfig build() {
            return new InteractionConfig(aimMode, rangeMode, staticRange, rangeThreshold, xRotSpeed, yRotSpeed, requiredTicksOnTarget, requiresLineOfSight, limitAngleFromCrosshair, maxXRotFromCrosshair, maxYRotFromCrosshair);
        }
    }

    // </generated-code>
}