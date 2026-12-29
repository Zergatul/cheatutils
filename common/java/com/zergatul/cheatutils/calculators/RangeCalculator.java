package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.AttackRange;

public class RangeCalculator {

    public static AttackRange withInteractionConfig(AttackRange range, InteractionConfig config) {
        return switch (config.rangeMode()) {
            case VANILLA -> range;
            case STATIC -> new AttackRange(
                    0, (float) config.staticRange(),
                    0, (float) config.staticRange(),
                    0, 1);
            // negative threshold can make range negative, which turns into positive range once squared
            case THRESHOLD -> new AttackRange(
                    range.minReach(), Math.max(range.maxReach() + (float) config.rangeThreshold(), 0),
                    range.minCreativeReach(), Math.max(range.maxCreativeReach() + (float) config.rangeThreshold(), 0),
                    range.hitboxMargin(), range.mobFactor());
        };
    }

    public static double getBlockInteractionRange(Player player, InteractionConfig config) {
        return switch (config.rangeMode()) {
            case VANILLA -> player.blockInteractionRange();
            case STATIC -> config.staticRange();
            case THRESHOLD -> Math.max(player.blockInteractionRange() + config.rangeThreshold(), 0);
        };
    }

    public static double getEntityInteractionRange(Player player, InteractionConfig config) {
        return switch (config.rangeMode()) {
            case VANILLA -> player.entityInteractionRange();
            case STATIC -> config.staticRange();
            case THRESHOLD -> Math.max(player.entityInteractionRange() + config.rangeThreshold(), 0);
        };
    }
}