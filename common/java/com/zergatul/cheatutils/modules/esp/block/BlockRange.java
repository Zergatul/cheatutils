package com.zergatul.cheatutils.modules.esp.block;

import java.util.function.IntPredicate;

// One query per block type, reused across all its sections. Distances are to the
// integer block origins, matching the original per-position range checks.
final class BlockRange implements IntPredicate {

    static final int OUTLINE = 1;
    static final int TRACER = 2;
    static final int OVERLAY = 4;

    interface Visitor {
        boolean visit(int x, int y, int z, int visuals);
    }

    final int minX, minY, minZ, maxX, maxY, maxZ;
    private final double x, y, z;
    private final double outline, tracer, overlay, maxDistanceSqr;
    private final Visitor visitor;
    private int originX, originY, originZ;
    private int inside, partial;

    BlockRange(double x, double y, double z, double outlineSqr, double tracerSqr, double overlaySqr, Visitor visitor) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.outline = outlineSqr;
        this.tracer = tracerSqr;
        this.overlay = overlaySqr;
        this.visitor = visitor;
        maxDistanceSqr = Math.max(outline, Math.max(tracer, overlay));
        double radius = Math.sqrt(maxDistanceSqr);
        minX = (int) Math.floor(x - radius) >> 4;
        minY = (int) Math.floor(y - radius) >> 4;
        minZ = (int) Math.floor(z - radius) >> 4;
        maxX = (int) Math.floor(x + radius) >> 4;
        maxY = (int) Math.floor(y + radius) >> 4;
        maxZ = (int) Math.floor(z + radius) >> 4;
    }

    boolean intersectsChunk(int cx, int cz) {
        return nearSqr(x, cx << 4) + nearSqr(z, cz << 4) < maxDistanceSqr;
    }

    boolean visitSection(int cx, int cy, int cz, SectionPositions section) {
        originX = cx << 4;
        originY = cy << 4;
        originZ = cz << 4;
        double near = nearSqr(x, originX) + nearSqr(y, originY) + nearSqr(z, originZ);
        int possible = visuals(near);
        if (possible == 0) {
            return true;
        }
        double far = farSqr(x, originX) + farSqr(y, originY) + farSqr(z, originZ);
        inside = visuals(far);
        partial = possible & ~inside;
        return section.visit(this);
    }

    @Override
    public boolean test(int index) {
        int bx = originX | (index & 15);
        int by = originY | (index >> 8);
        int bz = originZ | (index >> 4 & 15);
        int mask = inside;
        if (partial != 0) {
            double dx = bx - x;
            double dy = by - y;
            double dz = bz - z;
            mask |= partial & visuals(dx * dx + dy * dy + dz * dz);
        }
        return mask == 0 || visitor.visit(bx, by, bz, mask);
    }

    private int visuals(double distanceSqr) {
        return (distanceSqr < outline ? OUTLINE : 0) |
                (distanceSqr < tracer ? TRACER : 0) |
                (distanceSqr < overlay ? OVERLAY : 0);
    }

    private static double nearSqr(double p, int origin) {
        double d = p < origin ? origin - p : Math.max(0, p - (origin + 15));
        return d * d;
    }

    private static double farSqr(double p, int origin) {
        double d = Math.max(Math.abs(origin - p), Math.abs(origin + 15 - p));
        return d * d;
    }
}