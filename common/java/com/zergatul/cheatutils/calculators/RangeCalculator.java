package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.world.entity.player.Player;

public class RangeCalculator {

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