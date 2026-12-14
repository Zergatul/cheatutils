package com.zergatul.cheatutils.configs.utility;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Unified config to control how different modules handle interactions
 * @param aimMode
 * @param rangeMode
 * @param staticRange Applied when rangeMode=STATIC
 * @param rangeThreshold Applied when rangeMode=THRESHOLD
 * @param xRotSpeed In angles per second, applied when aimMode is CONTINUOUS_SILENT or CONTINUOUS_VISIBLE
 * @param yRotSpeed In angles per second, applied when aimMode is CONTINUOUS_SILENT or CONTINUOUS_VISIBLE
 * @param requiredTicksOnTarget How many previous ticks rotation sent to the server must hit the target before action;
 *                              applied when aimMode is CONTINUOUS_SILENT, CONTINUOUS_VISIBLE or MANUAL
 * @param requiresLineOfSight
 * @param limitAngleFromCrosshair Ignore targets too far from crosshair
 * @param maxXRotFromCrosshair Maximum X angle between crosshair and rotation that hits the target
 * @param maxYRotFromCrosshair Maximum Y angle between crosshair and rotation that hits the target
 * @param inventoryTransferSlots Only for using items and breaking blocks; which hotbar slots to use to auto-refill items from inventory
 * @param keepSelectedSlot Only for using items; selected hotbar slot is restored right after item use, so server sees
 *                         slot change only around item use. Breaking ignores it, changing tool resets break progress
 * @param attachToAir Only for using items; should we allow to place blocks with no support
 * @param actionIntervalTicks Only for using items and breaking blocks; minimum interval between item uses or breaking starts,
 *                            at least 1 tick; can be fractional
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
    double maxYRotFromCrosshair,
    ImmutableList<Integer> inventoryTransferSlots,
    boolean keepSelectedSlot,
    boolean attachToAir,
    double actionIntervalTicks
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

        inventoryTransferSlots = sanitizeInventoryTransferSlots(inventoryTransferSlots);
        // at most one item use per tick: different targets may need different rotations, and only one rotation is sent per tick
        actionIntervalTicks = MathUtils.clamp(actionIntervalTicks, 1, 100);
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
                .inventoryTransferSlots(ImmutableList.<Integer>empty().add(9))
                .keepSelectedSlot(false)
                .attachToAir(false)
                .actionIntervalTicks(1)
                .build();
    }

    private static ImmutableList<Integer> sanitizeInventoryTransferSlots(ImmutableList<Integer> list) {
        if (list == null) {
            return ImmutableList.empty();
        }

        boolean[] slots = new boolean[9];
        for (int slot : list) {
            if (1 <= slot && slot <= 9) {
                slots[slot - 1] = true;
            }
        }

        List<Integer> sanitized = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            if (slots[i]) {
                sanitized.add(i + 1);
            }
        }

        return new ImmutableList<>(sanitized);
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

    public InteractionConfig withInventoryTransferSlots(ImmutableList<Integer> inventoryTransferSlots) {
        return Builder.from(this).inventoryTransferSlots(inventoryTransferSlots).build();
    }

    public InteractionConfig withKeepSelectedSlot(boolean keepSelectedSlot) {
        return Builder.from(this).keepSelectedSlot(keepSelectedSlot).build();
    }

    public InteractionConfig withAttachToAir(boolean attachToAir) {
        return Builder.from(this).attachToAir(attachToAir).build();
    }

    public InteractionConfig withActionIntervalTicks(double actionIntervalTicks) {
        return Builder.from(this).actionIntervalTicks(actionIntervalTicks).build();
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
        private ImmutableList<Integer> inventoryTransferSlots;
        private boolean keepSelectedSlot;
        private boolean attachToAir;
        private double actionIntervalTicks;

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
                    .maxYRotFromCrosshair(config.maxYRotFromCrosshair)
                    .inventoryTransferSlots(config.inventoryTransferSlots)
                    .keepSelectedSlot(config.keepSelectedSlot)
                    .attachToAir(config.attachToAir)
                    .actionIntervalTicks(config.actionIntervalTicks);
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

        public Builder inventoryTransferSlots(ImmutableList<Integer> inventoryTransferSlots) {
            this.inventoryTransferSlots = inventoryTransferSlots;
            return this;
        }

        public Builder keepSelectedSlot(boolean keepSelectedSlot) {
            this.keepSelectedSlot = keepSelectedSlot;
            return this;
        }

        public Builder attachToAir(boolean attachToAir) {
            this.attachToAir = attachToAir;
            return this;
        }

        public Builder actionIntervalTicks(double actionIntervalTicks) {
            this.actionIntervalTicks = actionIntervalTicks;
            return this;
        }

        public InteractionConfig build() {
            return new InteractionConfig(aimMode, rangeMode, staticRange, rangeThreshold, xRotSpeed, yRotSpeed, requiredTicksOnTarget, requiresLineOfSight, limitAngleFromCrosshair, maxXRotFromCrosshair, maxYRotFromCrosshair, inventoryTransferSlots, keepSelectedSlot, attachToAir, actionIntervalTicks);
        }
    }

    // </generated-code>
}