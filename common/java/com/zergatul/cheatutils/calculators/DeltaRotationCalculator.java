package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.utils.MathUtils;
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
 * With {@link RotationLimits}, the search is restricted to the limits rectangle around the center rotation. The center
 * can differ from the rotation distance is measured from (continuous aiming starts from server rotation, while limits
 * are relative to client rotation). The closest point of the intersection of the hitting region and the rectangle is
 * one of:
 * <ul>
 *     <li>a point on an edge image inside the rectangle;</li>
 *     <li>a point where an edge image crosses the rectangle border, found by bisection between edge samples;</li>
 *     <li>a point on the rectangle border inside the hitting region. Distance along each rectangle side has a single
 *     minimum, so such a point is either the point on the side closest to the start rotation, or the end of hitting
 *     interval on the side, which is a crossing from above or a rectangle corner.</li>
 * </ul>
 * Limits are checked in coordinates relative to the center, where the yRot interval is centered at zero and never
 * crosses the ±180 seam.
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

        Search search = Search.unconstrained(position, getXRot(direction), getYRot(direction));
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
        double xRot = getXRot(direction);
        double yRot = getYRot(direction);
        return calculate(position, direction, xRot, yRot, bb, xRot, yRot, limits);
    }

    /**
     * Same as {@link #calculate(Vec3, Vec3, AABB, RotationLimits)}, but limits are relative to {@code center} instead
     * of {@code from}.
     * @param from rotation the delta is measured from
     * @param center rotation the limits are relative to
     * @return rotation delta that should be added to {@code from}; zero rotation if {@code from} hits the bounding box
     * and is within limits; {@code null} if no rotation within limits hits the bounding box
     */
    public static @Nullable Rotation calculate(Vec3 position, Rotation from, AABB bb, Rotation center, @Nullable RotationLimits limits) {
        Vec3 direction = viewVector(from);
        return calculate(position, direction, from.xRot(), from.yRot(), bb, center.xRot(), center.yRot(), limits);
    }

    /** Deflates bounding box a bit, so rotations calculated for box edges still hit the original box */
    public static AABB inset(AABB bb) {
        return bb.deflate(
                Math.min(MAX_INSET, bb.getXsize() / 4),
                Math.min(MAX_INSET, bb.getYsize() / 4),
                Math.min(MAX_INSET, bb.getZsize() / 4));
    }

    /** Checks if look ray with {@code rotation} hits the bounding box, using vanilla look vector math */
    public static boolean hits(Vec3 position, Rotation rotation, AABB bb) {
        return bb.contains(position) || hits(position, viewVector(rotation), bb);
    }

    // same as Entity.calculateViewVector, but doesn't require Entity class initialization (and bootstrap in tests)
    public static Vec3 viewVector(Rotation rotation) {
        float realXRot = rotation.xRot() * (float) (Math.PI / 180.0);
        float realYRot = -rotation.yRot() * (float) (Math.PI / 180.0);
        float yCos = Mth.cos(realYRot);
        float ySin = Mth.sin(realYRot);
        float xCos = Mth.cos(realXRot);
        float xSin = Mth.sin(realXRot);
        return new Vec3(ySin * xCos, -xSin, yCos * xCos);
    }

    private static @Nullable Rotation calculate(
            Vec3 position, Vec3 direction, double xRot, double yRot,
            AABB bb,
            double centerXRot, double centerYRot,
            @Nullable RotationLimits limits
    ) {
        boolean fromHits = bb.contains(position) || hits(position, direction, bb);
        if (limits == null) {
            if (fromHits) {
                return Rotation.ZERO;
            }

            Search search = Search.unconstrained(position, xRot, yRot);
            search.run(bb);
            return search.result();
        }

        double maxXRotOffset = Math.max(limits.maxXRot() - LIMIT_EPSILON, 0);
        double maxYRotOffset = Math.max(limits.maxYRot() - LIMIT_EPSILON, 0);
        double minXRot = Math.max(centerXRot - maxXRotOffset, -90);
        double maxXRot = Math.min(centerXRot + maxXRotOffset, 90);
        if (minXRot > maxXRot) {
            return null;
        }

        Search constrained = new Search(position, xRot, yRot, centerYRot, minXRot, maxXRot, maxYRotOffset);
        if (fromHits && constrained.contains(xRot, Mth.wrapDegrees(yRot - centerYRot), 0)) {
            return Rotation.ZERO;
        }

        // when start rotation hits the box, but is outside limits, closest point is not necessarily on edge images
        if (!fromHits) {
            Search unconstrained = Search.unconstrained(position, xRot, yRot);
            unconstrained.run(bb);
            Rotation result = unconstrained.result();
            assert result != null;
            if (constrained.contains(xRot + result.xRot(), Mth.wrapDegrees(yRot + result.yRot() - centerYRot), 0)) {
                return result;
            }
        }

        constrained.run(bb);
        return constrained.result();
    }

    private static boolean hits(Vec3 position, Vec3 direction, AABB bb) {
        // ray length should be enough to pass through the whole box
        double length = Math.sqrt(bb.distanceToSqr(position)) + bb.getXsize() + bb.getYsize() + bb.getZsize() + 1;
        return bb.clip(position, position.add(direction.scale(length))).isPresent();
    }

    private static double getXRot(Vec3 direction) {
        return getXRot(direction.x, direction.y, direction.z);
    }

    private static double getYRot(Vec3 direction) {
        return getYRot(direction.x, direction.z);
    }

    private static double getXRot(double dx, double dy, double dz) {
        return Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private static double getYRot(double dx, double dz) {
        return Math.toDegrees(Math.atan2(dz, dx)) - 90;
    }

    private static class Search {

        private final Vec3 position;
        // rotation distance is measured from
        private final double xRot;
        private final double yRot;
        // limits rectangle: absolute xRot range, and yRot offset range relative to centerYRot
        private final double centerYRot;
        private final double minXRot, maxXRot;
        private final double maxYRotOffset;
        private final boolean constrained;

        private double bestDistanceSqr = Double.POSITIVE_INFINITY;
        private double bestDeltaXRot, bestDeltaYRot;
        private double bestXRot, bestYRotOffset;

        // edge being processed
        private double x1, y1, z1, dx, dy, dz;
        private final double[] sampleXRot = new double[EDGE_SAMPLES + 1];
        private final double[] sampleYRotOffset = new double[EDGE_SAMPLES + 1];
        // result of the last compute() call
        private double deltaXRot, deltaYRot;
        private double pointXRot, pointYRotOffset;

        public Search(Vec3 position, double xRot, double yRot, double centerYRot, double minXRot, double maxXRot, double maxYRotOffset) {
            this.position = position;
            this.xRot = xRot;
            this.yRot = yRot;
            this.centerYRot = centerYRot;
            this.minXRot = minXRot;
            this.maxXRot = maxXRot;
            // yRot offset is always within [-180, 180]
            this.maxYRotOffset = maxYRotOffset >= 180 ? Double.POSITIVE_INFINITY : maxYRotOffset;
            this.constrained = Double.isFinite(minXRot) || Double.isFinite(maxXRot) || Double.isFinite(this.maxYRotOffset);
        }

        public static Search unconstrained(Vec3 position, double xRot, double yRot) {
            return new Search(
                    position, xRot, yRot, yRot,
                    Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                    Double.POSITIVE_INFINITY);
        }

        public boolean contains(double xRot, double yRotOffset, double tolerance) {
            return
                    xRot >= minXRot - tolerance && xRot <= maxXRot + tolerance &&
                    yRotOffset >= -maxYRotOffset - tolerance && yRotOffset <= maxYRotOffset + tolerance;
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

            if (constrained) {
                rectangle(bb);
            }
        }

        public @Nullable Rotation result() {
            if (bestDistanceSqr == Double.POSITIVE_INFINITY) {
                return null;
            }

            // + 0.0 turns -0.0 into 0.0, Rotation equality distinguishes them
            if (!constrained) {
                return new Rotation((float) (bestDeltaXRot + 0.0), (float) (bestDeltaYRot + 0.0));
            }

            double xRot = MathUtils.clamp(bestXRot, minXRot, maxXRot);
            double yRotOffset = MathUtils.clamp(bestYRotOffset, -maxYRotOffset, maxYRotOffset);
            return new Rotation(
                    (float) (xRot - this.xRot + 0.0),
                    (float) (Mth.wrapDegrees(centerYRot + yRotOffset - this.yRot) + 0.0));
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
                sampleXRot[i] = pointXRot;
                sampleYRotOffset[i] = pointYRotOffset;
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
                    crossing(i, sampleXRot, minXRot, true);
                    crossing(i, sampleXRot, maxXRot, true);
                    crossing(i, sampleYRotOffset, -maxYRotOffset, false);
                    crossing(i, sampleYRotOffset, maxYRotOffset, false);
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
                if (((isXRot ? pointXRot : pointYRotOffset) < bound) == below) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }

            // yRot offset can jump from 180 to -180 inside the interval, in this case point is outside limits
            evaluate(lo, CROSSING_TOLERANCE);
            evaluate(hi, CROSSING_TOLERANCE);
        }

        // points on the rectangle border, which are not on edge images
        private void rectangle(AABB bb) {
            boolean insideBox = bb.contains(position);
            double yRotOffset = Mth.wrapDegrees(yRot - centerYRot);

            // closest points on xRot sides
            double clampedYRotOffset = MathUtils.clamp(yRotOffset, -maxYRotOffset, maxYRotOffset);
            point(bb, insideBox, minXRot, clampedYRotOffset);
            point(bb, insideBox, maxXRot, clampedYRotOffset);

            if (Double.isFinite(maxYRotOffset)) {
                // closest points on yRot sides
                double clampedXRot = MathUtils.clamp(xRot, minXRot, maxXRot);
                point(bb, insideBox, clampedXRot, -maxYRotOffset);
                point(bb, insideBox, clampedXRot, maxYRotOffset);

                // corners
                point(bb, insideBox, minXRot, -maxYRotOffset);
                point(bb, insideBox, minXRot, maxYRotOffset);
                point(bb, insideBox, maxXRot, -maxYRotOffset);
                point(bb, insideBox, maxXRot, maxYRotOffset);
            }
        }

        private void point(AABB bb, boolean insideBox, double xRot, double yRotOffset) {
            double x = Math.toRadians(xRot);
            double y = Math.toRadians(-(centerYRot + yRotOffset));
            Vec3 direction = new Vec3(Math.sin(y) * Math.cos(x), -Math.sin(x), Math.cos(y) * Math.cos(x));
            if (insideBox || hits(position, direction, bb)) {
                consider(xRot - this.xRot, Mth.wrapDegrees(centerYRot + yRotOffset - yRot), xRot, yRotOffset);
            }
        }

        private static double t(int index) {
            return (double) index / EDGE_SAMPLES;
        }

        private void compute(double t) {
            double px = x1 + dx * t;
            double py = y1 + dy * t;
            double pz = z1 + dz * t;
            pointXRot = getXRot(px, py, pz);
            double pointYRot = getYRot(px, pz);
            pointYRotOffset = Mth.wrapDegrees(pointYRot - centerYRot);
            deltaXRot = pointXRot - xRot;
            deltaYRot = Mth.wrapDegrees(pointYRot - yRot);
        }

        // returns distance in rotation space to the edge point at parameter t, or infinity if point is outside limits;
        // updates best result
        private double evaluate(double t, double tolerance) {
            compute(t);
            if (!contains(pointXRot, pointYRotOffset, tolerance)) {
                return Double.POSITIVE_INFINITY;
            }

            return consider(deltaXRot, deltaYRot, pointXRot, pointYRotOffset);
        }

        private double consider(double deltaXRot, double deltaYRot, double xRot, double yRotOffset) {
            double distanceSqr = deltaXRot * deltaXRot + deltaYRot * deltaYRot;
            if (distanceSqr < bestDistanceSqr) {
                bestDistanceSqr = distanceSqr;
                bestDeltaXRot = deltaXRot;
                bestDeltaYRot = deltaYRot;
                bestXRot = xRot;
                bestYRotOffset = yRotOffset;
            }
            return distanceSqr;
        }
    }
}