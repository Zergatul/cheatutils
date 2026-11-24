package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Part of the clicked face where hit location gives required result
 * @param face clicked face
 * @param box flat box, min equals max along face axis
 * @param solid {@code false} for air placement: there is no block face to look at, so ray can cross area from any side
 */
@NullMarked
public record HitArea(Direction face, AABB box, boolean solid) {

    /** Points closer to area edges are not used, so float rotation still hits area. Limited by quarter of area size */
    private static final double EDGE = 0.05;

    /** Area on the side of {@code box} which {@code face} points to */
    public static HitArea of(AABB box, Direction face, boolean solid) {
        Direction.Axis axis = face.getAxis();
        double plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(axis) : box.min(axis);
        return new HitArea(face, withAxis(box, axis, plane, plane), solid);
    }

    /**
     * Restricts side face area to half of the block, see {@link HitHeight}
     * @param y block Y of the placed block
     * @return {@code null} when nothing is left
     */
    public @Nullable HitArea withHeight(HitHeight height, int y) {
        if (face.getAxis().isVertical() || height == HitHeight.ANY) {
            return this;
        }

        // slabs and stairs use top half when clickLocation.y - pos.y > 0.5
        double middle = y + 0.5;
        double minY = height == HitHeight.UPPER ? Math.max(box.minY, middle) : box.minY;
        double maxY = height == HitHeight.LOWER ? Math.min(box.maxY, middle) : box.maxY;
        if (minY >= maxY) {
            return null;
        }
        return new HitArea(face, withAxis(box, Direction.Axis.Y, minY, maxY), solid);
    }

    public Vec3 center() {
        return box.getCenter();
    }

    /**
     * Point where ray crosses area, not closer to area edges than {@link #EDGE}
     * @param direction doesn't have to be normalized
     * @return {@code null} when ray misses area, or crosses solid area from behind
     */
    public @Nullable Vec3 clip(Vec3 from, Vec3 direction) {
        Direction.Axis axis = face.getAxis();
        double d = direction.get(axis);
        if (d == 0) {
            return null;
        }
        if (solid && d * face.getAxisDirection().getStep() > 0) {
            // looking at the back side of the face
            return null;
        }

        double t = (box.min(axis) - from.get(axis)) / d;
        if (t <= 0) {
            return null;
        }

        Vec3 point = from.add(direction.scale(t));
        return contains(point) ? point : null;
    }

    /** Checks only coordinates along face plane, point doesn't have to be on the plane */
    public boolean contains(Vec3 point) {
        for (Direction.Axis axis : Direction.Axis.VALUES) {
            if (axis == face.getAxis()) {
                continue;
            }
            double inset = getInset(axis);
            double value = point.get(axis);
            if (value < box.min(axis) + inset || value > box.max(axis) - inset) {
                return false;
            }
        }
        return true;
    }

    /** Grid of points inside area, including points on the inset edges and center when {@code perAxis} is odd */
    public List<Vec3> samples(int perAxis) {
        Direction.Axis axis = face.getAxis();
        Direction.Axis u = axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        Direction.Axis v = axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        double plane = box.min(axis);
        double minU = box.min(u) + getInset(u);
        double minV = box.min(v) + getInset(v);
        double sizeU = box.max(u) - getInset(u) - minU;
        double sizeV = box.max(v) - getInset(v) - minV;

        List<Vec3> samples = new ArrayList<>(perAxis * perAxis);
        for (int i = 0; i < perAxis; i++) {
            for (int j = 0; j < perAxis; j++) {
                double valueU = perAxis == 1 ? minU + sizeU / 2 : minU + sizeU * i / (perAxis - 1);
                double valueV = perAxis == 1 ? minV + sizeV / 2 : minV + sizeV * j / (perAxis - 1);
                samples.add(point(axis, plane, u, valueU, v, valueV));
            }
        }
        return samples;
    }

    private double getInset(Direction.Axis axis) {
        return Math.min(EDGE, (box.max(axis) - box.min(axis)) / 4);
    }

    private static AABB withAxis(AABB box, Direction.Axis axis, double min, double max) {
        return switch (axis) {
            case X -> new AABB(min, box.minY, box.minZ, max, box.maxY, box.maxZ);
            case Y -> new AABB(box.minX, min, box.minZ, box.maxX, max, box.maxZ);
            case Z -> new AABB(box.minX, box.minY, min, box.maxX, box.maxY, max);
        };
    }

    private static Vec3 point(Direction.Axis a1, double v1, Direction.Axis a2, double v2, Direction.Axis a3, double v3) {
        double[] values = new double[3];
        values[a1.ordinal()] = v1;
        values[a2.ordinal()] = v2;
        values[a3.ordinal()] = v3;
        return new Vec3(values[0], values[1], values[2]);
    }
}