package com.zergatul.cheatutils.calculators;

import com.google.common.collect.AbstractIterator;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * Lazy version of {@code LocalPlayer.pick} (used by {@code LocalPlayer.raycastHitResult}). Vanilla returns only the
 * closest hit, this calculator returns every block outline and pickable entity hit along the ray.
 */
@NullMarked
public class RayCastCalculator {

    private final Level level;

    public RayCastCalculator(Level level) {
        this.level = level;
    }

    public Iterable<Entry> calculate(Entity exclude, Vec3 source, Rotation rotation, double range) {
        return calculate(exclude, source, Entity.calculateViewVector(rotation.xRot(), rotation.yRot()), range);
    }

    /**
     * Returns block outline and pickable entity hits ordered by distance from {@code source}. When block and entity
     * hits are at the same distance, block goes first, like in {@code LocalPlayer.pick}.
     * <p>
     * Hits are calculated while iterating. Entities are collected on the first {@code hasNext()}/{@code next()}
     * call, while blocks are read from the level as the iterator walks along the ray.
     * <p>
     * Known differences from vanilla:
     * <ul>
     *     <li>Part of a block outline that sticks out of its own cell (for example open shulker box lid) is ignored
     *     where the ray crosses it before entering the block's cell. Vanilla can report such hit,
     *     but only if the ray goes through the block's cell itself.</li>
     *     <li>All entities containing {@code source} are returned at distance 0. In {@code ProjectileUtil.getEntityHitResult}
     *     a containing entity can be replaced by another entity depending on iteration order.</li>
     * </ul>
     */
    public Iterable<Entry> calculate(Entity exclude, Vec3 source, Vec3 direction, double range) {
        if (range <= 0 || !Double.isFinite(range)) {
            return List.of();
        }

        // LocalPlayer.pick/Entity.pick: to = from + viewVector * range, view vector is not normalized
        Vec3 end = source.add(direction.x * range, direction.y * range, direction.z * range);
        // BlockGetter.traverseBlocks returns miss in this case
        if (source.equals(end)) {
            return List.of();
        }

        return () -> new HitIterator(exclude, source, end);
    }

    public static abstract sealed class Entry permits BlockEntry, EntityEntry {
        /** Point where ray intersects with the block outline or entity pick box */
        public abstract Vec3 getLocation();
    }

    public static final class BlockEntry extends Entry {

        private final BlockHitResult hitResult;

        private BlockEntry(BlockHitResult hitResult) {
            this.hitResult = hitResult;
        }

        @Override
        public Vec3 getLocation() {
            return hitResult.getLocation();
        }

        public BlockPos getBlockPos() {
            return hitResult.getBlockPos();
        }

        /** Hit face, same as vanilla would use for block interaction */
        public Direction getDirection() {
            return hitResult.getDirection();
        }

        /** {@code true} when the ray starts inside the block outline */
        public boolean isInside() {
            return hitResult.isInside();
        }

        public BlockHitResult getHitResult() {
            return hitResult;
        }
    }

    public static final class EntityEntry extends Entry {

        private final Entity entity;
        private final Vec3 location;

        private EntityEntry(Entity entity, Vec3 location) {
            this.entity = entity;
            this.location = location;
        }

        @Override
        public Vec3 getLocation() {
            return location;
        }

        public Entity getEntity() {
            return entity;
        }
    }

    private class HitIterator extends AbstractIterator<Entry> {

        private final Entity exclude;
        private final Vec3 source;
        private final Vec3 end;
        private final double lengthSqr;
        private final ClipContext context;
        private final Axis x;
        private final Axis y;
        private final Axis z;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private final PriorityQueue<Hit> hits = new PriorityQueue<>(Comparator
                .comparingDouble(Hit::distanceSqr)
                .thenComparing(hit -> hit.entry() instanceof EntityEntry));
        private @Nullable PriorityQueue<EntityCandidate> entities;
        /** Ray fraction where the next unchecked cell starts. Greater than 1 when all cells are checked. */
        private double cellFraction;

        private HitIterator(Entity exclude, Vec3 source, Vec3 end) {
            this.exclude = exclude;
            this.source = source;
            this.end = end;
            Vec3 delta = end.subtract(source);
            this.lengthSqr = delta.lengthSqr();
            // Entity.pick
            this.context = new ClipContext(source, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, exclude);
            this.x = new Axis(source.x, delta.x);
            this.y = new Axis(source.y, delta.y);
            this.z = new Axis(source.z, delta.z);
        }

        @Override
        protected @Nullable Entry computeNext() {
            if (entities == null) {
                entities = collectEntities();
            }

            while (true) {
                double cellDistanceSqr = cellFraction <= 1 ? cellFraction * cellFraction * lengthSqr : Double.POSITIVE_INFINITY;
                double entityDistanceSqr = entities.isEmpty() ? Double.POSITIVE_INFINITY : entities.element().minDistanceSqr();
                Hit hit = hits.peek();
                if (hit != null && isFinal(hit, cellDistanceSqr, entityDistanceSqr)) {
                    return hits.remove().entry();
                }
                if (cellFraction <= 1 && cellDistanceSqr <= entityDistanceSqr) {
                    checkCell();
                } else if (!entities.isEmpty()) {
                    checkEntity(entities.remove());
                } else {
                    return endOfData();
                }
            }
        }

        private PriorityQueue<EntityCandidate> collectEntities() {
            PriorityQueue<EntityCandidate> candidates = new PriorityQueue<>(Comparator.comparingDouble(EntityCandidate::minDistanceSqr));
            // LocalPlayer.pick searches around the camera entity box expanded along the ray.
            // We only need entities around the ray itself, since pick radius doesn't exceed 1.
            AABB area = new AABB(source, end).inflate(1);
            for (Entity entity : level.getEntities(exclude, area, EntitySelector.CAN_BE_PICKED)) {
                // ProjectileUtil.getEntityHitResult
                AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
                candidates.add(new EntityCandidate(entity, box, box.distanceToSqr(source)));
            }
            return candidates;
        }

        /**
         * Hit is final when no unchecked cell or entity can produce a hit ordered before it.
         * Hits from unchecked cells are not closer than {@code cellDistanceSqr} and win ties with entities.
         * Hits from unchecked entities are not closer than {@code entityDistanceSqr}.
         */
        private boolean isFinal(Hit hit, double cellDistanceSqr, double entityDistanceSqr) {
            boolean beforeCells = hit.entry() instanceof BlockEntry
                    ? hit.distanceSqr() <= cellDistanceSqr
                    : hit.distanceSqr() < cellDistanceSqr;
            return beforeCells && hit.distanceSqr() <= entityDistanceSqr;
        }

        private void checkCell() {
            double entryDistanceSqr = cellFraction * cellFraction * lengthSqr;
            pos.set(x.cell, y.cell, z.cell);
            // BlockGetter.clip, without fluid part since we use ClipContext.Fluid.NONE
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = context.getBlockShape(state, level, pos);
            if (!shape.isEmpty()) {
                // BlockHitResult keeps reference to the position
                BlockPos cellPos = pos.immutable();
                BlockHitResult hit = level.clipWithInteractionOverride(source, end, cellPos, shape, state);
                if (hit != null && source.distanceToSqr(hit.getLocation()) < entryDistanceSqr && !isInsideCell(shape)) {
                    // Outline sticks out of the cell and the ray crosses it before entering the cell.
                    // Such hit can be ordered before already returned hits, so use only part of the outline inside the cell.
                    shape = Shapes.joinUnoptimized(shape, Shapes.block(), BooleanOp.AND);
                    hit = level.clipWithInteractionOverride(source, end, cellPos, shape, state);
                }
                if (hit != null) {
                    hits.add(new Hit(new BlockEntry(hit), source.distanceToSqr(hit.getLocation())));
                }
            }

            // BlockGetter.traverseBlocks, including tie-breaking order between axes
            Axis axis = x.next < y.next ? (x.next < z.next ? x : z) : (y.next < z.next ? y : z);
            cellFraction = axis.next;
            if (cellFraction <= 1) {
                axis.advance();
            }
        }

        private void checkEntity(EntityCandidate candidate) {
            // ProjectileUtil.getEntityHitResult
            Entity entity = candidate.entity();
            AABB box = candidate.box();
            Optional<Vec3> clipPoint = box.clip(source, end);
            if (box.contains(source)) {
                if (entity.canBePickedFromInside()) {
                    addEntityHit(entity, clipPoint.orElse(source));
                }
            } else if (clipPoint.isPresent()) {
                // vanilla doesn't pick entities riding the same vehicle as the excluded entity
                if (entity.getRootVehicle() != exclude.getRootVehicle()) {
                    addEntityHit(entity, clipPoint.get());
                }
            }
        }

        private void addEntityHit(Entity entity, Vec3 location) {
            hits.add(new Hit(new EntityEntry(entity, location), source.distanceToSqr(location)));
        }

        private static boolean isInsideCell(VoxelShape shape) {
            for (Direction.Axis axis : Direction.Axis.VALUES) {
                if (shape.min(axis) < 0 || shape.max(axis) > 1) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Cell walk along one axis, see BlockGetter.traverseBlocks */
    private static class Axis {

        private final double source;
        private final double delta;
        private final int step;
        private int cell;
        /** Ray fraction where the ray enters the next cell along this axis */
        private double next;

        private Axis(double source, double delta) {
            this.source = source;
            this.delta = delta;
            this.step = Mth.sign(delta);
            this.cell = Mth.floor(source);
            updateNext();
        }

        private void advance() {
            cell += step;
            updateNext();
        }

        private void updateNext() {
            next = step == 0 ? Double.POSITIVE_INFINITY : (cell + (step > 0 ? 1.0 : 0.0) - source) / delta;
        }
    }

    private record Hit(Entry entry, double distanceSqr) {}

    private record EntityCandidate(Entity entity, AABB box, double minDistanceSqr) {}
}