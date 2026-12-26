package com.zergatul.cheatutils.utils;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Logic from {@link Player#getDestroySpeed}, for item which is not in the main hand
 */
public class AutoToolMiningSpeedCalculator {

    private final boolean submergedPenalty;

    public AutoToolMiningSpeedCalculator(Player player) {
        this(player.isEyeInFluid(FluidTags.WATER) && !EnchantmentHelper.hasAquaAffinity(player));
    }

    public AutoToolMiningSpeedCalculator(boolean submergedPenalty) {
        this.submergedPenalty = submergedPenalty;
    }

    public double getMiningSpeed(BlockState state, ItemStack item) {
        float speed = item.getDestroySpeed(state);
        if (speed > 1.0F) {
            int efficiency = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY, item);
            if (efficiency > 0) {
                speed += efficiency * efficiency + 1;
            }
        }
        if (submergedPenalty) {
            speed /= 5.0F;
        }
        // Haste, fatigue and the airborne penalty are shared by all candidates.
        return speed;
    }
}