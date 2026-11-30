package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Calculates the smallest rotation delta needed for a look ray to hit a bounding box.
 * Distance between rotations is measured as Euclidean distance in (xRot, yRot) degrees space, yRot delta is wrapped
 * into [-180, 180].
 * <p>
 * Directions that hit a convex box form a closed region in rotation space, and the boundary of this region consists of
 * directions towards box edges. So when current direction misses the box, the closest hitting rotation lies on the
 * image of one of 12 box edges. Each edge is sampled, and the best sample is refined with golden-section search.
 * <p>
 * With {@link RotationLimits}, the search is restricted to the limits rectangle. The closest point of the intersection
 * of the hitting region and the rectangle is either on an edge image inside the rectangle, or where an edge image
 * crosses the rectangle border: from any other point of the rectangle border inside the hitting region we can move
 * towards current rotation, staying in both regions. Crossings are found by bisection between edge samples.
 */
@NullMarked
public class DeltaRotationCalculator {

    private static final int EDGE_SAMPLES = 32;
    private static final int REFINE_ITERATIONS = 32;
    private static final int BISECT_ITERATIONS = 48;
    private static final double GOLDEN_RATIO = (Math.sqrt(5) - 1) / 2;
    /** Rotations exactly at box edges can miss the box after float rounding */
    private static final double MAX_INSET = 0.015625;
    /** Limits are shrunk a bit, so results stay within limits after float rounding */
    private static final double LIMIT_EPSILON = 1e-4;
    /** Bisection results can be slightly outside the limits rectangle, they are clamped into it */
    private static final double CROSSING_TOLERANCE = 1e-9;

    /**
     * @param position ray origin, normally player eyes position
     * @param direction look direction, unit vector
     * @param bb target bounding box
     * @return rotation delta (xRot, yRot) that should be added to current rotation, so look direction reaches the edge
     * of the bounding box; zero rotation if look direction already goes through the bounding box
     */
    public static Rotation calculate(Vec3 position, Vec3 direction, AABB bb) {
        if (bb.contains(position) || hits(position, direction, bb)) {
            return Rotation.ZERO;
        }

        Search search = Search.unconstrained(position, direction);
        search.run(bb);
        Rotation result = search.result();
        assert result != null;
        return result;
    }

    /**
     * Same as {@link #calculate(Vec3, Vec3, AABB)}, but the result should satisfy {@code limits}. Resulting xRot is
     * also kept within [-90, 90].
     * @param limits {@code null} for no limits
     * @return rotation delta within limits; zero rotation if look direction already goes through the bounding box;
     * {@code null} if no rotation within limits hits the bounding box
     */
    public static @Nullable Rotation calculate(Vec3 position, Vec3 direction, AABB bb, @Nullable RotationLimits limits) {
        if (limits == null) {
            return calculate(position, direction, bb);
        }

        if (bb.contains(position) || hits(position, direction, bb)) {
            return Rotation.ZERO;
        }

        Search unconstrained = Search.unconstrained(position, direction);
        unconstrained.run(bb);
        Rotation result = unconstrained.result();
        assert result != null;

        double xRot = getXRot(direction.x, direction.y, direction.z);
        double xRotDelta = Math.max(limits.xRotDelta() - LIMIT_EPSILON, 0);
        double yRotDelta = Math.max(limits.yRotDelta() - LIMIT_EPSILON, 0);
        double minDx = Math.max(-xRotDelta, -90 - xRot);
        double maxDx = Math.min(xRotDelta, 90 - xRot);
        double minDy = -yRotDelta;
        double maxDy = yRotDelta;
        if (minDx <= result.xRot() && result.xRot() <= maxDx && minDy <= result.yRot() && result.yRot() <= maxDy) {
            return result;
        }

        Search constrained = new Search(position, xRot, getYRot(direction.x, direction.z), minDx, maxDx, minDy, maxDy);
        constrained.run(bb);
        return constrained.result();
    }

    /** Deflates bounding box a bit, so rotations calculated for box edges still hit the original box */
    public static AABB inset(AABB bb) {
        return bb.deflate(
                Math.min(MAX_INSET, bb.getXsize() / 4),
                Math.min(MAX_INSET, bb.getYsize() / 4),
                Math.min(MAX_INSET, bb.getZsize() / 4));
    }

    private static boolean hits(Vec3 position, Vec3 direction, AABB bb) {
        // ray length should be enough to pass through the whole box
        double length = Math.sqrt(bb.distanceToSqr(position)) + bb.getXsize() + bb.getYsize() + bb.getZsize() + 1;
        return bb.clip(position, position.add(direction.scale(length))).isPresent();
    }

    private static double getXRot(double dx, double dy, double dz) {
        return Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private static double getYRot(double dx, double dz) {
        return Math.toDegrees(Math.atan2(dz, dx)) - 90;
    }

    private static class Search {

        private final Vec3 position;
        private final double xRot;
        private final double yRot;
        private final double minDx, maxDx, minDy, maxDy;
        private final boolean constrained;

        private double bestDistanceSqr = Double.POSITIVE_INFINITY;
        private double bestDeltaXRot;
        private double bestDeltaYRot;

        // edge being processed
        private double x1, y1, z1, dx, dy, dz;
        private final double[] sampleDx = new double[EDGE_SAMPLES + 1];
        private final double[] sampleDy = new double[EDGE_SAMPLES + 1];
        // result of the last compute() call
        private double deltaXRot, deltaYRot;

        public Search(Vec3 position, double xRot, double yRot, double minDx, double maxDx, double minDy, double maxDy) {
            this.position = position;
            this.xRot = xRot;
            this.yRot = yRot;
            this.minDx = minDx;
            this.maxDx = maxDx;
            this.minDy = minDy;
            this.maxDy = maxDy;
            this.constrained = Double.isFinite(minDx) || Double.isFinite(maxDx) || Double.isFinite(minDy) || Double.isFinite(maxDy);
        }

        public static Search unconstrained(Vec3 position, Vec3 direction) {
            return new Search(
                    position,
                    getXRot(direction.x, direction.y, direction.z),
                    getYRot(direction.x, direction.z),
                    Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                    Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
        }

        public void run(AABB bb) {
            double x1 = bb.minX, y1 = bb.minY, z1 = bb.minZ;
            double x2 = bb.maxX, y2 = bb.maxY, z2 = bb.maxZ;

            // edges along X
            edge(x1, y1, z1, x2, y1, z1);
            edge(x1, y2, z1, x2, y2, z1);
            edge(x1, y1, z2, x2, y1, z2);
            edge(x1, y2, z2, x2, y2, z2);
            // edges along Y
            edge(x1, y1, z1, x1, y2, z1);
            edge(x2, y1, z1, x2, y2, z1);
            edge(x1, y1, z2, x1, y2, z2);
            edge(x2, y1, z2, x2, y2, z2);
            // edges along Z
            edge(x1, y1, z1, x1, y1, z2);
            edge(x2, y1, z1, x2, y1, z2);
            edge(x1, y2, z1, x1, y2, z2);
            edge(x2, y2, z1, x2, y2, z2);
        }

        public @Nullable Rotation result() {
            if (bestDistanceSqr == Double.POSITIVE_INFINITY) {
                return null;
            }

            // + 0.0 turns -0.0 into 0.0, Rotation equality distinguishes them
            return new Rotation(
                    (float) (Mth.clamp(bestDeltaXRot, minDx, maxDx) + 0.0),
                    (float) (Mth.clamp(bestDeltaYRot, minDy, maxDy) + 0.0));
        }

        private void edge(double x1, double y1, double z1, double x2, double y2, double z2) {
            this.x1 = x1 - position.x;
            this.y1 = y1 - position.y;
            this.z1 = z1 - position.z;
            this.dx = x2 - x1;
            this.dy = y2 - y1;
            this.dz = z2 - z1;

            int bestIndex = -1;
            double bestSampleDistance = Double.POSITIVE_INFINITY;
            for (int i = 0; i <= EDGE_SAMPLES; i++) {
                double distance = evaluate(t(i), 0);
                sampleDx[i] = deltaXRot;
                sampleDy[i] = deltaYRot;
                if (distance < bestSampleDistance) {
                    bestSampleDistance = distance;
                    bestIndex = i;
                }
            }

            if (bestIndex >= 0) {
                refine(bestIndex);
            }

            if (constrained) {
                for (int i = 0; i < EDGE_SAMPLES; i++) {
                    crossing(i, sampleDx, minDx, true);
                    crossing(i, sampleDx, maxDx, true);
                    crossing(i, sampleDy, minDy, false);
                    crossing(i, sampleDy, maxDy, false);
                }
            }
        }

        // golden-section search around the sample, points outside limits have infinite distance
        private void refine(int index) {
            double a = t(Math.max(index - 1, 0));
            double b = t(Math.min(index + 1, EDGE_SAMPLES));
            double c = b - GOLDEN_RATIO * (b - a);
            double d = a + GOLDEN_RATIO * (b - a);
            double fc = evaluate(c, 0);
            double fd = evaluate(d, 0);
            for (int i = 0; i < REFINE_ITERATIONS; i++) {
                if (fc < fd) {
                    b = d;
                    d = c;
                    fd = fc;
                    c = b - GOLDEN_RATIO * (b - a);
                    fc = evaluate(c, 0);
                } else {
                    a = c;
                    c = d;
                    fc = fd;
                    d = a + GOLDEN_RATIO * (b - a);
                    fd = evaluate(d, 0);
                }
            }
        }

        // if edge image crosses limit line between samples, find crossing point by bisection
        private void crossing(int index, double[] values, double bound, boolean isXRot) {
            if (!Double.isFinite(bound)) {
                return;
            }

            boolean below = values[index] < bound;
            if (below == (values[index + 1] < bound)) {
                return;
            }

            double lo = t(index);
            double hi = t(index + 1);
            for (int i = 0; i < BISECT_ITERATIONS; i++) {
                double mid = (lo + hi) / 2;
                compute(mid);
                if (((isXRot ? deltaXRot : deltaYRot) < bound) == below) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }

            // yRot delta can jump from 180 to -180 inside the interval, in this case point is outside limits
            evaluate(lo, CROSSING_TOLERANCE);
            evaluate(hi, CROSSING_TOLERANCE);
        }

        private static double t(int index) {
            return (double) index / EDGE_SAMPLES;
        }

        private void compute(double t) {
            double px = x1 + dx * t;
            double py = y1 + dy * t;
            double pz = z1 + dz * t;
            deltaXRot = getXRot(px, py, pz) - xRot;
            deltaYRot = Mth.wrapDegrees(getYRot(px, pz) - yRot);
        }

        // returns distance in rotation space to the edge point at parameter t, or infinity if point is outside limits;
        // updates best result
        private double evaluate(double t, double tolerance) {
            compute(t);
            if (deltaXRot < minDx - tolerance || deltaXRot > maxDx + tolerance || deltaYRot < minDy - tolerance || deltaYRot > maxDy + tolerance) {
                return Double.POSITIVE_INFINITY;
            }

            double distanceSqr = deltaXRot * deltaXRot + deltaYRot * deltaYRot;
            if (distanceSqr < bestDistanceSqr) {
                bestDistanceSqr = distanceSqr;
                bestDeltaXRot = deltaXRot;
                bestDeltaYRot = deltaYRot;
            }
            return distanceSqr;
        }
    }
}