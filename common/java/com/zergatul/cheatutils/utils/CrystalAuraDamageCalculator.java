package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public interface CrystalAuraDamageCalculator {

    /**
     * How far from crystal positions in reach targets are searched. Crystal damages entities up to 12 blocks away
     * (twice {@link DamageUtils#END_CRYSTAL_EXPLOSION_RADIUS}), but damage more than 6 blocks away is too low to matter
     * in crystal PvP, and smaller margin keeps target list and level slice small.
     */
    double TARGET_SEARCH_MARGIN = 6;

    /**
     * @param center eye position
     * @param reach max distance from eyes to positions where crystals are placed or attacked
     */
    void begin(Level level, CrystalAuraConfig config, Vec3 center, double reach);
    void end();
    BlockGetter getBlockGetter();
    float calculateEndCrystalDamage(Vec3 crystalPosition, LivingEntity entity);
    float calculatePossibleDamage(LivingEntity self, List<LivingEntity> targets, Vec3 crystalPosition);
    float calculatePossibleDamage(LivingEntity self, List<LivingEntity> targets, Vec3 crystalPosition, BlockPos overridePos);
}