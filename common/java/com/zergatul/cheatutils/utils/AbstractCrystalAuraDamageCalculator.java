package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

public abstract class AbstractCrystalAuraDamageCalculator implements CrystalAuraDamageCalculator {

    /** Sample points closer than this to the top or the sides of the block under crystal are not assumed to be covered */
    private static final double EDGE_MARGIN = 0.001;

    protected BlockGetter level;
    private Difficulty difficulty;
    private DamageSource damageSource;
    private double minTargetDamage;
    private double maxSelfDamage;
    /** Entity state doesn't change during calculation, and the same entities are used for every crystal position */
    private final Map<LivingEntity, DamageUtils.Reductions> reductions = new Reference2ObjectOpenHashMap<>();

    @Override
    public void begin(Level level, CrystalAuraConfig config, Vec3 center, double reach) {
        this.level = level;
        this.difficulty = level.getDifficulty();
        this.damageSource = level.damageSources().explosion(null);
        this.minTargetDamage = config.minTargetDamage();
        this.maxSelfDamage = config.maxSelfDamage();
        reductions.clear();
    }

    @Override
    public void end() {
        level = null;
        difficulty = null;
        damageSource = null;
        reductions.clear();
    }

    @Override
    public float calculateEndCrystalDamage(Vec3 crystalPosition, LivingEntity entity) {
        return calculateEndCrystalDamage(crystalPosition, entity, getCoveredBelowY(crystalPosition), true);
    }

    @Override
    public float calculateMaxEndCrystalDamage(Vec3 crystalPosition, LivingEntity entity) {
        return calculateEndCrystalDamage(crystalPosition, entity, getCoveredBelowY(crystalPosition), false);
    }

    @Override
    public float calculatePossibleDamage(LivingEntity self, List<LivingEntity> targets, Vec3 crystalPosition) {
        // target bound is not checked, position calculator skips positions by it before damage calculation
        double coveredBelowY = getCoveredBelowY(crystalPosition);

        // ray casts for one entity can save ray casts for all targets, and the bound can save them too
        if (calculateEndCrystalDamage(crystalPosition, self, coveredBelowY, false) > maxSelfDamage &&
                calculateEndCrystalDamage(crystalPosition, self, coveredBelowY, true) > maxSelfDamage) {
            return 0;
        }

        float targetDamage = 0;
        for (LivingEntity target : targets) {
            targetDamage += calculateEndCrystalDamage(crystalPosition, target, coveredBelowY, true);
        }

        return targetDamage < minTargetDamage ? 0 : targetDamage;
    }

    @Override
    public float calculatePossibleDamage(LivingEntity self, List<LivingEntity> targets, Vec3 crystalPosition, BlockPos overridePos) {
        pushBlockStateOverride(overridePos, Blocks.OBSIDIAN.defaultBlockState());
        float damage = calculatePossibleDamage(self, targets, crystalPosition);
        popBlockStateOverride();
        return damage;
    }

    @Override
    public float calculateMaxPossibleDamage(List<LivingEntity> targets, Vec3 crystalPosition) {
        return calculateMaxPossibleDamage(targets, crystalPosition, getCoveredBelowY(crystalPosition));
    }

    @Override
    public float calculateMaxPossibleDamage(List<LivingEntity> targets, Vec3 crystalPosition, BlockPos overridePos) {
        pushBlockStateOverride(overridePos, Blocks.OBSIDIAN.defaultBlockState());
        float damage = calculateMaxPossibleDamage(targets, crystalPosition);
        popBlockStateOverride();
        return damage;
    }

    /**
     * @param coveredBelowY sample points at this height or lower are covered by the block crystal stands on,
     *                      implementation can count them as blocked without ray casts
     */
    protected abstract float getSeenPercent(Vec3 center, AABB bb, LivingEntity entity, double coveredBelowY);

    protected abstract void pushBlockStateOverride(BlockPos pos, BlockState state);

    protected abstract void popBlockStateOverride();

    protected static int getLevelSliceRadius(double reach) {
        return (int) Math.ceil(reach + TARGET_SEARCH_MARGIN) + 1;
    }

    private float calculateMaxPossibleDamage(List<LivingEntity> targets, Vec3 crystalPosition, double coveredBelowY) {
        // same order of additions as in calculatePossibleDamage, so the sum is an upper bound too
        float targetDamage = 0;
        for (LivingEntity target : targets) {
            targetDamage += calculateEndCrystalDamage(crystalPosition, target, coveredBelowY, false);
        }

        return targetDamage < minTargetDamage ? 0 : targetDamage;
    }

    /**
     * Damage with exposure bound is an upper bound: damage grows with exposure, and every reduction step grows with
     * damage. Float rounding keeps that order, and with the same exposure the calculation is exactly the same.
     * @param rayCast {@code false} for upper bound
     */
    private float calculateEndCrystalDamage(Vec3 crystalPosition, LivingEntity entity, double coveredBelowY, boolean rayCast) {
        float doubleRadius = DamageUtils.END_CRYSTAL_EXPLOSION_RADIUS * 2.0F;
        double distanceModifier = Math.sqrt(entity.distanceToSqr(crystalPosition)) / doubleRadius;
        if (distanceModifier > 1.0) {
            return 0;
        }

        // logic from ExplosionDamageCalculator.getEntityDamageAmount
        AABB bb = entity.getBoundingBox();
        float exposure = rayCast ? getSeenPercent(crystalPosition, bb, entity, coveredBelowY) : getMaxSeenPercent(bb, coveredBelowY);
        double pow = (1.0 - distanceModifier) * exposure;
        float damage = (float) ((pow * pow + pow) / 2.0 * 7.0 * doubleRadius + 1.0);
        return getReductions(entity).apply(damage);
    }

    private DamageUtils.Reductions getReductions(LivingEntity entity) {
        DamageUtils.Reductions value = reductions.get(entity);
        if (value == null) {
            value = DamageUtils.Reductions.of(difficulty, entity, damageSource);
            reductions.put(entity, value);
        }
        return value;
    }

    /**
     * Upper bound of {@link #getSeenPercent} without ray casts: all sample points above {@code coveredBelowY} can see
     * the crystal. Sample points are the same as in {@code getSeenPercent}.
     */
    private static float getMaxSeenPercent(AABB bb, double coveredBelowY) {
        if (coveredBelowY == Double.NEGATIVE_INFINITY) {
            return 1.0F;
        }

        double xs = 1.0 / ((bb.maxX - bb.minX) * 2.0 + 1.0);
        double ys = 1.0 / ((bb.maxY - bb.minY) * 2.0 + 1.0);
        double zs = 1.0 / ((bb.maxZ - bb.minZ) * 2.0 + 1.0);
        if (xs < 0.0 || ys < 0.0 || zs < 0.0) {
            return 0.0F;
        }

        int xCount = 0;
        for (double xx = 0.0; xx <= 1.0; xx += xs) {
            xCount++;
        }
        int zCount = 0;
        for (double zz = 0.0; zz <= 1.0; zz += zs) {
            zCount++;
        }
        int yCount = 0;
        int visibleY = 0;
        for (double yy = 0.0; yy <= 1.0; yy += ys) {
            if (Mth.lerp(yy, bb.minY, bb.maxY) > coveredBelowY) {
                visibleY++;
            }
            yCount++;
        }

        return (float) (visibleY * xCount * zCount) / (xCount * yCount * zCount);
    }

    /**
     * When crystal stands exactly on top of a full block, not on its edge, ray from any point below the crystal ends
     * inside that block, and ray casts count it as blocked.
     * @return height at or below which sample points are covered, negative infinity when nothing is covered for sure
     */
    private double getCoveredBelowY(Vec3 crystalPosition) {
        double y = crystalPosition.y;
        if (y != Math.floor(y) || !isInside(crystalPosition.x) || !isInside(crystalPosition.z)) {
            return Double.NEGATIVE_INFINITY;
        }

        BlockGetter level = getBlockGetter();
        BlockPos below = BlockPos.containing(crystalPosition.x, y - 1, crystalPosition.z);
        if (!level.getBlockState(below).isCollisionShapeFullBlock(level, below)) {
            return Double.NEGATIVE_INFINITY;
        }

        // margin keeps rays long enough, ray casts ignore very short rays
        return y - EDGE_MARGIN;
    }

    private static boolean isInside(double coordinate) {
        double fraction = coordinate - Math.floor(coordinate);
        return fraction > EDGE_MARGIN && fraction < 1 - EDGE_MARGIN;
    }
}