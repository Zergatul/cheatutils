package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

@SuppressWarnings("unused")
public record FlyHackConfig(
        boolean enabled,
        float speedBlocksPerSecond,
        boolean bypassesEnabled,
        BypassMode bypassMode,
        boolean sendExtraMovementPackets,
        int serverJumpInterval,
        int antiFlyInterval,
        double antiFlyDistance
) implements ImmutableConfig, ToggleableConfig<FlyHackConfig> {

    // At steady speed, full forward input adds 0.98 * flyingSpeed each tick
    // and air drag retains 91% of the previous tick's horizontal movement.
    private static final double SPEED_FACTOR = 20 * 0.98 / (1 - 0.91);
    // Keep the displayed default short while preserving vanilla's exact 0.05 ability speed.
    public static final float DEFAULT_SPEED = 10.89f;

    public enum BypassMode { VANILLA_ANTI_FLY, SERVER_JUMP }

    public FlyHackConfig {
        if (bypassMode == null) {
            bypassMode = BypassMode.VANILLA_ANTI_FLY;
        }
        serverJumpInterval = serverJumpInterval == 0 ? 10 : Math.max(1, serverJumpInterval);
        speedBlocksPerSecond = MathUtils.clamp(speedBlocksPerSecond, toBlocksPerSecond(0.001f), toBlocksPerSecond(10f));
        antiFlyInterval = MathUtils.clamp(antiFlyInterval, 2, 200);
        antiFlyDistance = MathUtils.clamp(antiFlyDistance, 0.001, 1);
    }

    public static float toBlocksPerSecond(float abilitySpeed) {
        return abilitySpeed == 0.05f ? DEFAULT_SPEED : (float) (abilitySpeed * SPEED_FACTOR);
    }

    public float abilitySpeed() {
        return speedBlocksPerSecond == DEFAULT_SPEED ? 0.05f : (float) (speedBlocksPerSecond / SPEED_FACTOR);
    }

    public static FlyHackConfig defaults() {
        return new Builder()
                .enabled(false)
                .speedBlocksPerSecond(DEFAULT_SPEED)
                .bypassesEnabled(false)
                .bypassMode(BypassMode.VANILLA_ANTI_FLY)
                .sendExtraMovementPackets(true)
                .serverJumpInterval(10)
                .antiFlyInterval(40)
                .antiFlyDistance(0.05)
                .build();
    }

    // <generated-code>

    public FlyHackConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public FlyHackConfig withSpeedBlocksPerSecond(float speedBlocksPerSecond) {
        return Builder.from(this).speedBlocksPerSecond(speedBlocksPerSecond).build();
    }

    public FlyHackConfig withBypassesEnabled(boolean bypassesEnabled) {
        return Builder.from(this).bypassesEnabled(bypassesEnabled).build();
    }

    public FlyHackConfig withBypassMode(BypassMode bypassMode) {
        return Builder.from(this).bypassMode(bypassMode).build();
    }

    public FlyHackConfig withSendExtraMovementPackets(boolean sendExtraMovementPackets) {
        return Builder.from(this).sendExtraMovementPackets(sendExtraMovementPackets).build();
    }

    public FlyHackConfig withServerJumpInterval(int serverJumpInterval) {
        return Builder.from(this).serverJumpInterval(serverJumpInterval).build();
    }

    public FlyHackConfig withAntiFlyInterval(int antiFlyInterval) {
        return Builder.from(this).antiFlyInterval(antiFlyInterval).build();
    }

    public FlyHackConfig withAntiFlyDistance(double antiFlyDistance) {
        return Builder.from(this).antiFlyDistance(antiFlyDistance).build();
    }

    public static class Builder {

        private boolean enabled;
        private float speedBlocksPerSecond;
        private boolean bypassesEnabled;
        private BypassMode bypassMode;
        private boolean sendExtraMovementPackets;
        private int serverJumpInterval;
        private int antiFlyInterval;
        private double antiFlyDistance;

        private Builder() {}

        public static Builder from(FlyHackConfig config) {
            return new Builder()
                    .enabled(config.enabled)
                    .speedBlocksPerSecond(config.speedBlocksPerSecond)
                    .bypassesEnabled(config.bypassesEnabled)
                    .bypassMode(config.bypassMode)
                    .sendExtraMovementPackets(config.sendExtraMovementPackets)
                    .serverJumpInterval(config.serverJumpInterval)
                    .antiFlyInterval(config.antiFlyInterval)
                    .antiFlyDistance(config.antiFlyDistance);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder speedBlocksPerSecond(float speedBlocksPerSecond) {
            this.speedBlocksPerSecond = speedBlocksPerSecond;
            return this;
        }

        public Builder bypassesEnabled(boolean bypassesEnabled) {
            this.bypassesEnabled = bypassesEnabled;
            return this;
        }

        public Builder bypassMode(BypassMode bypassMode) {
            this.bypassMode = bypassMode;
            return this;
        }

        public Builder sendExtraMovementPackets(boolean sendExtraMovementPackets) {
            this.sendExtraMovementPackets = sendExtraMovementPackets;
            return this;
        }

        public Builder serverJumpInterval(int serverJumpInterval) {
            this.serverJumpInterval = serverJumpInterval;
            return this;
        }

        public Builder antiFlyInterval(int antiFlyInterval) {
            this.antiFlyInterval = antiFlyInterval;
            return this;
        }

        public Builder antiFlyDistance(double antiFlyDistance) {
            this.antiFlyDistance = antiFlyDistance;
            return this;
        }

        public FlyHackConfig build() {
            return new FlyHackConfig(enabled, speedBlocksPerSecond, bypassesEnabled, bypassMode, sendExtraMovementPackets, serverJumpInterval, antiFlyInterval, antiFlyDistance);
        }
    }

    // </generated-code>
}