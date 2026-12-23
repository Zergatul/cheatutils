package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

/**
 * @param seed text from the user, parsed in the same way as on the world creation screen.
 *             Not a number, because JavaScript loses precision of large values.
 */
public record PhantomServerConfig(
        boolean enabled,
        String seed,
        boolean showStructures,
        boolean showChestLoot,
        double chestLootDistance
) implements ImmutableConfig, ToggleableConfig<PhantomServerConfig> {

    public PhantomServerConfig {
        seed = seed == null ? "" : seed.trim();
        chestLootDistance = MathUtils.clamp(chestLootDistance, 0, 1e9);
    }

    public static PhantomServerConfig defaults() {
        return new Builder()
                .enabled(false)
                .seed("")
                .showStructures(true)
                .showChestLoot(true)
                .chestLootDistance(100)
                .build();
    }

    // <generated-code>

    public PhantomServerConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public PhantomServerConfig withSeed(String seed) {
        return Builder.from(this).seed(seed).build();
    }

    public PhantomServerConfig withShowStructures(boolean showStructures) {
        return Builder.from(this).showStructures(showStructures).build();
    }

    public PhantomServerConfig withShowChestLoot(boolean showChestLoot) {
        return Builder.from(this).showChestLoot(showChestLoot).build();
    }

    public PhantomServerConfig withChestLootDistance(double chestLootDistance) {
        return Builder.from(this).chestLootDistance(chestLootDistance).build();
    }

    public static class Builder {

        private boolean enabled;
        private String seed;
        private boolean showStructures;
        private boolean showChestLoot;
        private double chestLootDistance;

        private Builder() {}

        public static Builder from(PhantomServerConfig config) {
            return new Builder()
                    .enabled(config.enabled)
                    .seed(config.seed)
                    .showStructures(config.showStructures)
                    .showChestLoot(config.showChestLoot)
                    .chestLootDistance(config.chestLootDistance);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder seed(String seed) {
            this.seed = seed;
            return this;
        }

        public Builder showStructures(boolean showStructures) {
            this.showStructures = showStructures;
            return this;
        }

        public Builder showChestLoot(boolean showChestLoot) {
            this.showChestLoot = showChestLoot;
            return this;
        }

        public Builder chestLootDistance(double chestLootDistance) {
            this.chestLootDistance = chestLootDistance;
            return this;
        }

        public PhantomServerConfig build() {
            return new PhantomServerConfig(enabled, seed, showStructures, showChestLoot, chestLootDistance);
        }
    }

    // </generated-code>
}