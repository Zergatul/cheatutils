package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Calculates the smallest rotation delta needed for a look ray to hit a bounding box.
 * Distance between rotations is measured as Euclidean distance in (xRot, yRot) degrees space, yRot delta is wrapped
 * into [-180, 180].
 * <p>
 * Directions that hit a convex box form a closed region in rotation space, and the boundary of this region consists of
 * directions towards box edges. So when current direction misses the box, the closest hitting rotation lies on the
 * image of one of 12 box edges. Each edge is sampled, and the best sample is refined with golden-section search.
 */
public class DeltaRotationCalculator {

    private static final int EDGE_SAMPLES = 32;
    private static final int REFINE_ITERATIONS = 32;
    private static final double GOLDEN_RATIO = (Math.sqrt(5) - 1) / 2;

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

        double xRot = getXRot(direction.x, direction.y, direction.z);
        double yRot = getYRot(direction.x, direction.z);
        Search search = new Search(position, xRot, yRot);

        double x1 = bb.minX, y1 = bb.minY, z1 = bb.minZ;
        double x2 = bb.maxX, y2 = bb.maxY, z2 = bb.maxZ;

        // edges along X
        search.edge(x1, y1, z1, x2, y1, z1);
        search.edge(x1, y2, z1, x2, y2, z1);
        search.edge(x1, y1, z2, x2, y1, z2);
        search.edge(x1, y2, z2, x2, y2, z2);
        // edges along Y
        search.edge(x1, y1, z1, x1, y2, z1);
        search.edge(x2, y1, z1, x2, y2, z1);
        search.edge(x1, y1, z2, x1, y2, z2);
        search.edge(x2, y1, z2, x2, y2, z2);
        // edges along Z
        search.edge(x1, y1, z1, x1, y1, z2);
        search.edge(x2, y1, z1, x2, y1, z2);
        search.edge(x1, y2, z1, x1, y2, z2);
        search.edge(x2, y2, z1, x2, y2, z2);

        return new Rotation((float) search.bestDeltaXRot, (float) search.bestDeltaYRot);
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

        private double bestDistanceSqr = Double.POSITIVE_INFINITY;
        private double bestDeltaXRot;
        private double bestDeltaYRot;

        // edge being processed
        private double x1, y1, z1, dx, dy, dz;

        public Search(Vec3 position, double xRot, double yRot) {
            this.position = position;
            this.xRot = xRot;
            this.yRot = yRot;
        }

        public void edge(double x1, double y1, double z1, double x2, double y2, double z2) {
            this.x1 = x1 - position.x;
            this.y1 = y1 - position.y;
            this.z1 = z1 - position.z;
            this.dx = x2 - x1;
            this.dy = y2 - y1;
            this.dz = z2 - z1;

            int bestIndex = 0;
            double bestSampleDistance = Double.POSITIVE_INFINITY;
            for (int i = 0; i <= EDGE_SAMPLES; i++) {
                double distance = evaluate((double) i / EDGE_SAMPLES);
                if (distance < bestSampleDistance) {
                    bestSampleDistance = distance;
                    bestIndex = i;
                }
            }

            double a = (double) Math.max(bestIndex - 1, 0) / EDGE_SAMPLES;
            double b = (double) Math.min(bestIndex + 1, EDGE_SAMPLES) / EDGE_SAMPLES;
            double c = b - GOLDEN_RATIO * (b - a);
            double d = a + GOLDEN_RATIO * (b - a);
            double fc = evaluate(c);
            double fd = evaluate(d);
            for (int i = 0; i < REFINE_ITERATIONS; i++) {
                if (fc < fd) {
                    b = d;
                    d = c;
                    fd = fc;
                    c = b - GOLDEN_RATIO * (b - a);
                    fc = evaluate(c);
                } else {
                    a = c;
                    c = d;
                    fc = fd;
                    d = a + GOLDEN_RATIO * (b - a);
                    fd = evaluate(d);
                }
            }
        }

        // returns distance in rotation space to the edge point at parameter t, and updates best result
        private double evaluate(double t) {
            double px = x1 + dx * t;
            double py = y1 + dy * t;
            double pz = z1 + dz * t;
            double deltaXRot = getXRot(px, py, pz) - xRot;
            double deltaYRot = Mth.wrapDegrees(getYRot(px, pz) - yRot);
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