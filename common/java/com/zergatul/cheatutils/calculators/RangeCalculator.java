package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.wrappers.InteractionRange;
import net.minecraft.world.entity.player.Player;

public class RangeCalculator {

    public static double getBlockInteractionRange(Player player, InteractionConfig config) {
        return switch (config.rangeMode()) {
            case VANILLA -> InteractionRange.getBlock(player);
            case STATIC -> config.staticRange();
            case THRESHOLD -> Math.max(InteractionRange.getBlock(player) + config.rangeThreshold(), 0);
        };
    }

    public static double getEntityInteractionRange(Player player, InteractionConfig config) {
        return switch (config.rangeMode()) {
            case VANILLA -> InteractionRange.getEntity(player);
            case STATIC -> config.staticRange();
            case THRESHOLD -> Math.max(InteractionRange.getEntity(player) + config.rangeThreshold(), 0);
        };
    }
}