package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.MathUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

import java.util.Objects;

/**
 * @param place Placing crystals and support obsidian
 * @param attack Breaking crystals
 * @param breakDelay Ticks between crystal attacks, 0 and 1 both mean every tick
 */
public record CrystalAuraConfig(
        boolean enabled,
        double minTargetDamage,
        double maxSelfDamage,
        boolean pauseOnItemUse,
        boolean pauseOnMining,
        ImmutableList<EntityType<?>> targets,
        boolean autoPlace,
        InteractionConfig place,
        boolean autoPlaceSupport,
        boolean autoBreak,
        InteractionConfig attack,
        int breakDelay,
        boolean fastBreak,
        int crystalAge
) implements ImmutableConfig, ToggleableConfig<CrystalAuraConfig> {

    public CrystalAuraConfig {
        minTargetDamage = MathUtils.clamp(minTargetDamage, 0, 100);
        maxSelfDamage = MathUtils.clamp(maxSelfDamage, 0, 100);

        if (targets == null) {
            targets = ImmutableList.empty();
        }
        targets = targets.removeAll(Objects::isNull);

        if (place == null) {
            place = InteractionConfig.defaults();
        }
        if (attack == null) {
            attack = InteractionConfig.defaults();
        }

        breakDelay = MathUtils.clamp(breakDelay, 0, 20);
        crystalAge = MathUtils.clamp(crystalAge, 0, 20);
    }

    public static CrystalAuraConfig defaults() {
        return new Builder()
                .enabled(false)
                .minTargetDamage(6)
                .maxSelfDamage(6)
                .pauseOnItemUse(true)
                .pauseOnMining(true)
                .targets(ImmutableList.from(EntityTypes.PLAYER))
                .autoPlace(true)
                .place(InteractionConfig.defaults())
                .autoPlaceSupport(true)
                .autoBreak(true)
                .attack(InteractionConfig.defaults())
                .breakDelay(1)
                .fastBreak(true)
                .crystalAge(0)
                .build();
    }

    // <generated-code>

    public CrystalAuraConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public CrystalAuraConfig withMinTargetDamage(double minTargetDamage) {
        return Builder.from(this).minTargetDamage(minTargetDamage).build();
    }

    public CrystalAuraConfig withMaxSelfDamage(double maxSelfDamage) {
        return Builder.from(this).maxSelfDamage(maxSelfDamage).build();
    }

    public CrystalAuraConfig withPauseOnItemUse(boolean pauseOnItemUse) {
        return Builder.from(this).pauseOnItemUse(pauseOnItemUse).build();
    }

    public CrystalAuraConfig withPauseOnMining(boolean pauseOnMining) {
        return Builder.from(this).pauseOnMining(pauseOnMining).build();
    }

    public CrystalAuraConfig withTargets(ImmutableList<EntityType<?>> targets) {
        return Builder.from(this).targets(targets).build();
    }

    public CrystalAuraConfig withAutoPlace(boolean autoPlace) {
        return Builder.from(this).autoPlace(autoPlace).build();
    }

    public CrystalAuraConfig withPlace(InteractionConfig place) {
        return Builder.from(this).place(place).build();
    }

    public CrystalAuraConfig withAutoPlaceSupport(boolean autoPlaceSupport) {
        return Builder.from(this).autoPlaceSupport(autoPlaceSupport).build();
    }

    public CrystalAuraConfig withAutoBreak(boolean autoBreak) {
        return Builder.from(this).autoBreak(autoBreak).build();
    }

    public CrystalAuraConfig withAttack(InteractionConfig attack) {
        return Builder.from(this).attack(attack).build();
    }

    public CrystalAuraConfig withBreakDelay(int breakDelay) {
        return Builder.from(this).breakDelay(breakDelay).build();
    }

    public CrystalAuraConfig withFastBreak(boolean fastBreak) {
        return Builder.from(this).fastBreak(fastBreak).build();
    }

    public CrystalAuraConfig withCrystalAge(int crystalAge) {
        return Builder.from(this).crystalAge(crystalAge).build();
    }

    public static class Builder {

        private boolean enabled;
        private double minTargetDamage;
        private double maxSelfDamage;
        private boolean pauseOnItemUse;
        private boolean pauseOnMining;
        private ImmutableList<EntityType<?>> targets;
        private boolean autoPlace;
        private InteractionConfig place;
        private boolean autoPlaceSupport;
        private boolean autoBreak;
        private InteractionConfig attack;
        private int breakDelay;
        private boolean fastBreak;
        private int crystalAge;

        private Builder() {}

        public static Builder from(CrystalAuraConfig config) {
            return new Builder()
                    .enabled(config.enabled)
                    .minTargetDamage(config.minTargetDamage)
                    .maxSelfDamage(config.maxSelfDamage)
                    .pauseOnItemUse(config.pauseOnItemUse)
                    .pauseOnMining(config.pauseOnMining)
                    .targets(config.targets)
                    .autoPlace(config.autoPlace)
                    .place(config.place)
                    .autoPlaceSupport(config.autoPlaceSupport)
                    .autoBreak(config.autoBreak)
                    .attack(config.attack)
                    .breakDelay(config.breakDelay)
                    .fastBreak(config.fastBreak)
                    .crystalAge(config.crystalAge);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder minTargetDamage(double minTargetDamage) {
            this.minTargetDamage = minTargetDamage;
            return this;
        }

        public Builder maxSelfDamage(double maxSelfDamage) {
            this.maxSelfDamage = maxSelfDamage;
            return this;
        }

        public Builder pauseOnItemUse(boolean pauseOnItemUse) {
            this.pauseOnItemUse = pauseOnItemUse;
            return this;
        }

        public Builder pauseOnMining(boolean pauseOnMining) {
            this.pauseOnMining = pauseOnMining;
            return this;
        }

        public Builder targets(ImmutableList<EntityType<?>> targets) {
            this.targets = targets;
            return this;
        }

        public Builder autoPlace(boolean autoPlace) {
            this.autoPlace = autoPlace;
            return this;
        }

        public Builder place(InteractionConfig place) {
            this.place = place;
            return this;
        }

        public Builder autoPlaceSupport(boolean autoPlaceSupport) {
            this.autoPlaceSupport = autoPlaceSupport;
            return this;
        }

        public Builder autoBreak(boolean autoBreak) {
            this.autoBreak = autoBreak;
            return this;
        }

        public Builder attack(InteractionConfig attack) {
            this.attack = attack;
            return this;
        }

        public Builder breakDelay(int breakDelay) {
            this.breakDelay = breakDelay;
            return this;
        }

        public Builder fastBreak(boolean fastBreak) {
            this.fastBreak = fastBreak;
            return this;
        }

        public Builder crystalAge(int crystalAge) {
            this.crystalAge = crystalAge;
            return this;
        }

        public CrystalAuraConfig build() {
            return new CrystalAuraConfig(enabled, minTargetDamage, maxSelfDamage, pauseOnItemUse, pauseOnMining, targets, autoPlace, place, autoPlaceSupport, autoBreak, attack, breakDelay, fastBreak, crystalAge);
        }
    }

    // </generated-code>
}