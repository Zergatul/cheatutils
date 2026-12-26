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

    /**
     * Upper bound of {@link #calculateEndCrystalDamage} without ray casts. Only the block crystal stands on covers the
     * entity, any other block can be in the way or not.
     */
    float calculateMaxEndCrystalDamage(Vec3 crystalPosition, LivingEntity entity);

    /**
     * Doesn't check {@link #calculateMaxPossibleDamage}, call it first to skip positions without ray casts.
     * @return total target damage, 0 when it is below Min Target Damage or self damage is above Max Self Damage
     */
    float calculatePossibleDamage(LivingEntity self, List<LivingEntity> targets, Vec3 crystalPosition);

    /** Same as {@link #calculatePossibleDamage(LivingEntity, List, Vec3)} with obsidian at {@code overridePos} */
    float calculatePossibleDamage(LivingEntity self, List<LivingEntity> targets, Vec3 crystalPosition, BlockPos overridePos);

    /**
     * Upper bound of {@link #calculatePossibleDamage} without ray casts: total of {@link #calculateMaxEndCrystalDamage}
     * for targets, 0 when even that is below Min Target Damage. Self damage is not checked.
     */
    float calculateMaxPossibleDamage(List<LivingEntity> targets, Vec3 crystalPosition);

    /** Same as {@link #calculateMaxPossibleDamage(List, Vec3)} with obsidian at {@code overridePos} */
    float calculateMaxPossibleDamage(List<LivingEntity> targets, Vec3 crystalPosition, BlockPos overridePos);
}