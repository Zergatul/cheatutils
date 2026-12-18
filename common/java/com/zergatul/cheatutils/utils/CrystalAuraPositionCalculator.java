package com.zergatul.cheatutils.utils;

import com.google.common.collect.Iterators;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.*;

/**
 * Finds positions for Crystal Aura placements in the current tick and ranks them by damage, best first. All positions
 * get only cheap checks and damage bound without ray casts, damage itself is calculated only for positions which can be
 * the next best, see {@link LazyRanking}. {@link com.zergatul.cheatutils.calculators.ItemUseCalculator} checks if
 * position can actually be used with current interaction settings, and takes the first one it can use, so usually
 * damage is calculated only for a few positions.
 * <p>
 * Support positions are scanned only when there is no crystal position at all.
 */
@NullMarked
public class CrystalAuraPositionCalculator {

    private final LazyRanking<Candidate> crystals = new LazyRanking<>(this::getDamage);
    private final LazyRanking<Candidate> supports = new LazyRanking<>(this::getDamage);
    /** Positions with damage bound, support ones are added when they are scanned */
    private final Map<BlockPos, Candidate> candidates = new HashMap<>();
    private @Nullable Search search;
    private boolean supportsScanned;

    /**
     * Scans crystal positions, positions and damage are valid until {@link #end()}, while damage calculator is in the
     * same calculation
     * @param placeReach max distance from eyes to clicked block
     * @param attackReach when not {@code null}, spawned crystal must be in this reach, so module can break it
     * @param support use support positions when there is no crystal position
     * @param attachToAir when {@code false}, support position needs neighbor block to click on
     */
    public void begin(
            Level level,
            LivingEntity self,
            Vec3 eyePos,
            double placeReach,
            @Nullable Double attackReach,
            boolean support,
            boolean attachToAir,
            List<LivingEntity> targets,
            CrystalAuraDamageCalculator calculator
    ) {
        end();
        Search search = new Search(level, self, eyePos, placeReach, attackReach, support, attachToAir, targets, calculator);
        this.search = search;
        scanCrystalPositions(search);
    }

    public void end() {
        search = null;
        supportsScanned = false;
        crystals.clear();
        supports.clear();
        candidates.clear();
    }

    /**
     * Obsidian or bedrock blocks to place crystal on, or positions to place support obsidian into when there is no such
     * block; best damage first
     */
    public Iterable<BlockPos> getPositions() {
        return () -> {
            LazyRanking<Candidate> ranking = getRanking();
            return ranking != null ? Iterators.transform(ranking.iterator(), Candidate::pos) : Collections.emptyIterator();
        };
    }

    /** @return {@code null} when position is not in {@link #getPositions()} */
    public @Nullable Placement getPlacement(BlockPos pos) {
        Candidate candidate = candidates.get(pos);
        if (candidate == null && getRanking() == supports) {
            // support positions could be scanned just now
            candidate = candidates.get(pos);
        }
        return candidate != null && getDamage(candidate) > 0 ? candidate.placement() : null;
    }

    private @Nullable LazyRanking<Candidate> getRanking() {
        Search search = this.search;
        if (search == null) {
            return null;
        }
        if (crystals.get(0) != null) {
            return crystals;
        }
        if (!search.support()) {
            return null;
        }
        if (!supportsScanned) {
            supportsScanned = true;
            scanSupportPositions(search);
        }
        return supports;
    }

    private float getDamage(Candidate candidate) {
        if (Float.isNaN(candidate.damage)) {
            Search search = Objects.requireNonNull(this.search);
            CrystalAuraDamageCalculator calculator = search.calculator();
            candidate.damage = switch (candidate.placement()) {
                case CRYSTAL -> calculator.calculatePossibleDamage(search.self(), search.targets(), candidate.crystalPosition());
                case SUPPORT -> calculator.calculatePossibleDamage(search.self(), search.targets(), candidate.crystalPosition(), candidate.pos());
            };
        }
        return candidate.damage;
    }

    private void scanCrystalPositions(Search search) {
        BlockGetter levelSlice = search.calculator().getBlockGetter();
        BlockPos.MutableBlockPos crystalPos = new BlockPos.MutableBlockPos();
        for (BlockPos pos : getScanPositions(search.level(), search.eyePos(), search.placeReach())) {
            BlockState state = levelSlice.getBlockState(pos);
            if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) {
                continue;
            }

            crystalPos.setWithOffset(pos, Direction.UP);
            if (!levelSlice.getBlockState(crystalPos).isAir()) {
                continue;
            }

            if (!isInPlaceReach(pos, search.eyePos(), search.placeReach()) || !isInAttackReach(crystalPos, search.eyePos(), search.attackReach())) {
                continue;
            }

            // same check as EndCrystalItem.useOn
            if (!search.level().getEntities(null, new AABB(crystalPos.getX(), crystalPos.getY(), crystalPos.getZ(), crystalPos.getX() + 1, crystalPos.getY() + 2, crystalPos.getZ() + 1)).isEmpty()) {
                continue;
            }

            addCandidate(crystals, search, pos, crystalPos, Placement.CRYSTAL);
        }
    }

    private void scanSupportPositions(Search search) {
        BlockGetter levelSlice = search.calculator().getBlockGetter();
        BlockPos.MutableBlockPos crystalPos = new BlockPos.MutableBlockPos();
        for (BlockPos pos : getScanPositions(search.level(), search.eyePos(), search.placeReach())) {
            BlockState state = levelSlice.getBlockState(pos);
            if (!state.canBeReplaced()) {
                continue;
            }

            crystalPos.setWithOffset(pos, Direction.UP);
            if (!levelSlice.getBlockState(crystalPos).isAir()) {
                continue;
            }

            if (!isInPlaceReach(pos, search.eyePos(), search.placeReach()) || !isInAttackReach(crystalPos, search.eyePos(), search.attackReach())) {
                continue;
            }

            if (!search.attachToAir() && !hasSupport(levelSlice, pos)) {
                continue;
            }

            // support block and crystal above it
            if (!search.level().getEntities(null, new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 3, pos.getZ() + 1)).isEmpty()) {
                continue;
            }

            addCandidate(supports, search, pos, crystalPos, Placement.SUPPORT);
        }
    }

    private void addCandidate(LazyRanking<Candidate> ranking, Search search, BlockPos pos, BlockPos crystalPos, Placement placement) {
        Vec3 crystalPosition = Vec3.atBottomCenterOf(crystalPos);
        CrystalAuraDamageCalculator calculator = search.calculator();
        float bound = switch (placement) {
            case CRYSTAL -> calculator.calculateMaxPossibleDamage(search.targets(), crystalPosition);
            // crystal will stand on support, it covers targets below the crystal
            case SUPPORT -> calculator.calculateMaxPossibleDamage(search.targets(), crystalPosition, pos);
        };
        if (bound <= 0) {
            // not enough damage even without ray casts
            return;
        }

        Candidate candidate = new Candidate(pos.immutable(), crystalPosition, placement);
        candidates.put(candidate.pos(), candidate);
        ranking.add(candidate, bound);
    }

    /**
     * Block positions which can be within reach from eyes, iterator reuses mutable position. Server doesn't accept
     * clicks on blocks outside build height, and blocks can't be placed there.
     */
    private static Iterable<BlockPos> getScanPositions(Level level, Vec3 eyePos, double reach) {
        BlockPos eye = BlockPos.containing(eyePos);
        int radius = (int) Math.ceil(reach);
        int minY = Math.max(eye.getY() - radius, level.getMinBuildHeight());
        int maxY = Math.min(eye.getY() + radius, level.getMaxBuildHeight() - 1);
        if (minY > maxY) {
            // betweenClosed doesn't stop with empty range
            return List.of();
        }
        return BlockPos.betweenClosed(eye.getX() - radius, minY, eye.getZ() - radius, eye.getX() + radius, maxY, eye.getZ() + radius);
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

        AABB box = EntityType.END_CRYSTAL.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(crystalPos));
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

    public enum Placement {
        /** Position is obsidian or bedrock block, crystal is placed on it */
        CRYSTAL,
        /** Position is replaceable, support obsidian is placed into it */
        SUPPORT
    }

    private record Search(
            Level level,
            LivingEntity self,
            Vec3 eyePos,
            double placeReach,
            @Nullable Double attackReach,
            boolean support,
            boolean attachToAir,
            List<LivingEntity> targets,
            CrystalAuraDamageCalculator calculator
    ) {}

    private static final class Candidate {

        private final BlockPos pos;
        private final Vec3 crystalPosition;
        private final Placement placement;
        /** Calculated on first request */
        private float damage = Float.NaN;

        private Candidate(BlockPos pos, Vec3 crystalPosition, Placement placement) {
            this.pos = pos;
            this.crystalPosition = crystalPosition;
            this.placement = placement;
        }

        public BlockPos pos() {
            return pos;
        }

        public Vec3 crystalPosition() {
            return crystalPosition;
        }

        public Placement placement() {
            return placement;
        }
    }
}