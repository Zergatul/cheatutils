package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.MathUtils;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;

import java.util.Objects;

public record KillAuraConfig(
        boolean enabled,
        InteractionConfig attack,
        KillAuraDelayMode delayMode,
        int attackTickInterval,
        double extraTicks,
        ImmutableList<KillAuraPriorityEntry> priorities,
        boolean doNotAttackOnItemUse
) implements ImmutableConfig, ToggleableConfig<KillAuraConfig> {

    public KillAuraConfig {
        if (attack == null) {
            attack = InteractionConfig.defaults();
        }
        if (delayMode == null) {
            delayMode = KillAuraDelayMode.CONST_DELAY;
        }

        attackTickInterval = MathUtils.clamp(attackTickInterval, 1, 100);
        extraTicks = MathUtils.clamp(extraTicks, -10, 1000);

        if (priorities == null) {
            priorities = ImmutableList.empty();
        }

        priorities = priorities.removeAll(Objects::isNull);
        priorities = addPredefinedIfMissing(priorities, KillAuraPredefinedPriority.ENEMIES);
        priorities = addPredefinedIfMissing(priorities, KillAuraPredefinedPriority.ENEMIES_WO_PIGLINS);
    }

    public static KillAuraConfig defaults() {
        return new Builder()
                .enabled(false)
                .attack(InteractionConfig.defaults())
                .delayMode(KillAuraDelayMode.CONST_DELAY)
                .attackTickInterval(5)
                .extraTicks(0)
                .priorities(ImmutableList.<KillAuraPriorityEntry>empty()
                        .add(new KillAuraPredefinedPriorityEntry(KillAuraPredefinedPriority.ENEMIES, true))
                        .add(new KillAuraPredefinedPriorityEntry(KillAuraPredefinedPriority.ENEMIES_WO_PIGLINS, false))
                        .add(new KillAuraClassPriorityEntry("Players", null, RemotePlayer.class, false))
                        .add(new KillAuraClassPriorityEntry("Shulker Bullets", null, ShulkerBullet.class, false))
                        .add(new KillAuraClassPriorityEntry("Fireballs", null, Fireball.class, false)))
                .doNotAttackOnItemUse(false)
                .build();
    }

    private static ImmutableList<KillAuraPriorityEntry> addPredefinedIfMissing(ImmutableList<KillAuraPriorityEntry> priorities, KillAuraPredefinedPriority priority) {
        if (!priorities.contains(e -> e instanceof KillAuraPredefinedPriorityEntry predefined && predefined.priority() == priority)) {
            return priorities.add(new KillAuraPredefinedPriorityEntry(priority, false));
        } else {
            return priorities;
        }
    }

    // <generated-code>

    public KillAuraConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public KillAuraConfig withAttack(InteractionConfig attack) {
        return Builder.from(this).attack(attack).build();
    }

    public KillAuraConfig withDelayMode(KillAuraDelayMode delayMode) {
        return Builder.from(this).delayMode(delayMode).build();
    }

    public KillAuraConfig withAttackTickInterval(int attackTickInterval) {
        return Builder.from(this).attackTickInterval(attackTickInterval).build();
    }

    public KillAuraConfig withExtraTicks(double extraTicks) {
        return Builder.from(this).extraTicks(extraTicks).build();
    }

    public KillAuraConfig withPriorities(ImmutableList<KillAuraPriorityEntry> priorities) {
        return Builder.from(this).priorities(priorities).build();
    }

    public KillAuraConfig withDoNotAttackOnItemUse(boolean doNotAttackOnItemUse) {
        return Builder.from(this).doNotAttackOnItemUse(doNotAttackOnItemUse).build();
    }

    public static class Builder {

        private boolean enabled;
        private InteractionConfig attack;
        private KillAuraDelayMode delayMode;
        private int attackTickInterval;
        private double extraTicks;
        private ImmutableList<KillAuraPriorityEntry> priorities;
        private boolean doNotAttackOnItemUse;

        private Builder() {}

        public static Builder from(KillAuraConfig config) {
            return new Builder()
                    .enabled(config.enabled)
                    .attack(config.attack)
                    .delayMode(config.delayMode)
                    .attackTickInterval(config.attackTickInterval)
                    .extraTicks(config.extraTicks)
                    .priorities(config.priorities)
                    .doNotAttackOnItemUse(config.doNotAttackOnItemUse);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder attack(InteractionConfig attack) {
            this.attack = attack;
            return this;
        }

        public Builder delayMode(KillAuraDelayMode delayMode) {
            this.delayMode = delayMode;
            return this;
        }

        public Builder attackTickInterval(int attackTickInterval) {
            this.attackTickInterval = attackTickInterval;
            return this;
        }

        public Builder extraTicks(double extraTicks) {
            this.extraTicks = extraTicks;
            return this;
        }

        public Builder priorities(ImmutableList<KillAuraPriorityEntry> priorities) {
            this.priorities = priorities;
            return this;
        }

        public Builder doNotAttackOnItemUse(boolean doNotAttackOnItemUse) {
            this.doNotAttackOnItemUse = doNotAttackOnItemUse;
            return this;
        }

        public KillAuraConfig build() {
            return new KillAuraConfig(enabled, attack, delayMode, attackTickInterval, extraTicks, priorities, doNotAttackOnItemUse);
        }
    }

    // </generated-code>
}