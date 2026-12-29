package com.zergatul.cheatutils.utils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Finds positions for Crystal Aura placements and sorts them by damage. Only cheap checks are done here, before damage
 * calculation; {@link com.zergatul.cheatutils.calculators.ItemUseCalculator} checks if position can actually be used
 * with current interaction settings.
 */
@NullMarked
public class CrystalAuraPositionCalculator {

    /**
     * Obsidian or bedrock blocks to place crystal on, best damage first
     * @param placeReach max distance from eyes to clicked block
     * @param attackReach when not {@code null}, spawned crystal must be in this reach, so module can break it
     */
    public static List<Candidate> findCrystalPlacements(
            Level level,
            LivingEntity self,
            Vec3 eyePos,
            double placeReach,
            @Nullable Double attackReach,
            List<LivingEntity> targets,
            CrystalAuraDamageCalculator calculator
    ) {
        BlockGetter levelSlice = calculator.getBlockGetter();
        List<Candidate> candidates = new ArrayList<>();
        BlockPos.MutableBlockPos crystalPos = new BlockPos.MutableBlockPos();
        for (BlockPos pos : getScanPositions(eyePos, placeReach)) {
            BlockState state = levelSlice.getBlockState(pos);
            if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) {
                continue;
            }

            crystalPos.setWithOffset(pos, Direction.UP);
            if (!levelSlice.getBlockState(crystalPos).isAir()) {
                continue;
            }

            if (!isInPlaceReach(pos, eyePos, placeReach) || !isInAttackReach(crystalPos, eyePos, attackReach)) {
                continue;
            }

            // same check as EndCrystalItem.useOn
            if (!level.getEntities(null, new AABB(crystalPos.getX(), crystalPos.getY(), crystalPos.getZ(), crystalPos.getX() + 1, crystalPos.getY() + 2, crystalPos.getZ() + 1)).isEmpty()) {
                continue;
            }

            float damage = calculator.calculatePossibleDamage(self, targets, Vec3.atBottomCenterOf(crystalPos));
            if (damage > 0) {
                candidates.add(new Candidate(pos.immutable(), damage));
            }
        }

        candidates.sort(Comparator.comparingDouble(Candidate::damage).reversed());
        return candidates;
    }

    /**
     * Positions to place support obsidian into, so crystal can be placed on it, best damage first
     * @param placeReach max distance from eyes to support position, crystal is placed by clicking it
     * @param attackReach when not {@code null}, spawned crystal must be in this reach, so module can break it
     * @param attachToAir when {@code false}, support position needs neighbor block to click on
     */
    public static List<Candidate> findSupportPlacements(
            Level level,
            LivingEntity self,
            Vec3 eyePos,
            double placeReach,
            @Nullable Double attackReach,
            boolean attachToAir,
            List<LivingEntity> targets,
            CrystalAuraDamageCalculator calculator
    ) {
        BlockGetter levelSlice = calculator.getBlockGetter();
        List<Candidate> candidates = new ArrayList<>();
        BlockPos.MutableBlockPos crystalPos = new BlockPos.MutableBlockPos();
        for (BlockPos pos : getScanPositions(eyePos, placeReach)) {
            BlockState state = levelSlice.getBlockState(pos);
            if (!state.canBeReplaced()) {
                continue;
            }

            crystalPos.setWithOffset(pos, Direction.UP);
            if (!levelSlice.getBlockState(crystalPos).isAir()) {
                continue;
            }

            if (!isInPlaceReach(pos, eyePos, placeReach) || !isInAttackReach(crystalPos, eyePos, attackReach)) {
                continue;
            }

            if (!attachToAir && !hasSupport(levelSlice, pos)) {
                continue;
            }

            // support block and crystal above it
            if (!level.getEntities(null, new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 3, pos.getZ() + 1)).isEmpty()) {
                continue;
            }

            float damage = calculator.calculatePossibleDamage(self, targets, Vec3.atBottomCenterOf(crystalPos), pos);
            if (damage > 0) {
                candidates.add(new Candidate(pos.immutable(), damage));
            }
        }

        candidates.sort(Comparator.comparingDouble(Candidate::damage).reversed());
        return candidates;
    }

    /** Block positions which can be within reach from eyes, iterator reuses mutable position */
    private static Iterable<BlockPos> getScanPositions(Vec3 eyePos, double reach) {
        BlockPos eye = BlockPos.containing(eyePos);
        int radius = (int) Math.ceil(reach);
        return BlockPos.betweenClosed(eye.getX() - radius, eye.getY() - radius, eye.getZ() - radius, eye.getX() + radius, eye.getY() + radius, eye.getZ() + radius);
    }

    /** Same check as ItemUsePlanner, server checks distance from eyes to clicked block */
    private static boolean isInPlaceReach(BlockPos clicked, Vec3 eyePos, double reach) {
        return new AABB(clicked).distanceToSqr(eyePos) < reach * reach;
    }

    /** Same check as attack calculators, distance from eyes to crystal bounding box */
    private static boolean isInAttackReach(BlockPos crystalPos, Vec3 eyePos, @Nullable Double reach) {
        if (reach == null) {
            return true;
        }

        AABB box = EntityTypes.END_CRYSTAL.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(crystalPos));
        return box.distanceToSqr(eyePos) <= reach * reach;
    }

    /** Cheap check before damage calculation, planner does full check later */
    private static boolean hasSupport(BlockGetter level, BlockPos pos) {
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            if (!level.getBlockState(neighbor.setWithOffset(pos, direction)).canBeReplaced()) {
                return true;
            }
        }
        return false;
    }

    /** @param pos clicked block for crystal, position for support */
    public record Candidate(BlockPos pos, float damage) {}
}