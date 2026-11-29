package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.world.item.component.AttackRange;

public class RangeCalculator {

    public static AttackRange withInteractionConfig(AttackRange range, InteractionConfig config) {
        return switch (config.rangeMode()) {
            case VANILLA -> range;
            case STATIC -> new AttackRange(
                    0, (float) config.staticRange(),
                    0, (float) config.staticRange(),
                    0, 1);
            case THRESHOLD -> new AttackRange(
                    range.minReach(), range.maxReach() + (float) config.rangeThreshold(),
                    range.minCreativeReach(), range.maxCreativeReach() + (float) config.rangeThreshold(),
                    range.hitboxMargin(), range.mobFactor());
        };
    }
}