package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.DeltaRotationCalculator;
import com.zergatul.cheatutils.calculators.RotationLimits;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class DeltaRotationCalculatorTests {

    private static final Vec3 ORIGIN = Vec3.ZERO;
    private static final double EPSILON = 1e-3;

    @Test
    public void zeroWhenLookingThroughBox() {
        AABB bb = new AABB(-0.3, -0.9, 4, 0.3, 0.9, 4.6);

        assertZero(DeltaRotationCalculator.calculate(ORIGIN, direction(0, 0), bb));
        assertZero(DeltaRotationCalculator.calculate(ORIGIN, direction(10, 3), bb));
    }

    @Test
    public void zeroWhenInsideBox() {
        AABB bb = new AABB(-1, -1, -1, 1, 1, 1);

        assertZero(DeltaRotationCalculator.calculate(ORIGIN, direction(0, 0), bb));
        assertZero(DeltaRotationCalculator.calculate(ORIGIN, direction(-90, 0), bb));
    }

    @Test
    public void yRotOnly() {
        // box to the east of look direction, closest vertical edge is (2, *, 5)
        AABB bb = new AABB(2, -1, 4, 3, 1, 5);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(0, 0), bb);

        assertEquals(0, delta.xRot(), EPSILON);
        assertEquals(-Math.toDegrees(Math.atan2(2, 5)), delta.yRot(), EPSILON);
        assertMinimal(ORIGIN, new Rotation(0, 0), bb, delta);
    }

    @Test
    public void xRotOnly() {
        // box above look direction, closest horizontal edge is (*, 2, 4)
        AABB bb = new AABB(-0.5, 2, 3, 0.5, 3, 4);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(0, 0), bb);

        assertEquals(-Math.toDegrees(Math.atan2(2, 4)), delta.xRot(), EPSILON);
        assertEquals(0, delta.yRot(), EPSILON);
        assertMinimal(ORIGIN, new Rotation(0, 0), bb, delta);
    }

    @Test
    public void bothAxes() {
        AABB bb = new AABB(-3, 1.5, 3, -2, 2.5, 4);
        Rotation current = new Rotation(5, 10);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb);

        assertTrue(delta.xRot() < -1);
        assertTrue(delta.yRot() > 1);
        assertMinimal(ORIGIN, current, bb, delta);
    }

    @Test
    public void wrapsYRot() {
        // looking almost north, target is on the other side of yRot=180 boundary
        Vec3 center = direction(0, -170).scale(5);
        AABB bb = AABB.ofSize(center, 0.6, 1.8, 0.6);
        Rotation current = new Rotation(0, 175);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb);

        assertEquals(0, delta.xRot(), EPSILON);
        assertTrue(delta.yRot() > 10 && delta.yRot() < 15, "yRot delta: " + delta.yRot());
        assertMinimal(ORIGIN, current, bb, delta);
    }

    @Test
    public void boxAbovePlayer() {
        AABB bb = new AABB(-1, 3, -1, 1, 4, 1);
        Rotation current = new Rotation(0, 30);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb);

        // turning towards box corner reduces required xRot change, so both axes are rotated
        assertTrue(delta.xRot() < -60);
        assertTrue(delta.yRot() > 1);
        assertMinimal(ORIGIN, current, bb, delta);
    }

    @Test
    public void boxBehindPlayer() {
        AABB bb = new AABB(-0.3, -0.9, -4.6, 0.3, 0.9, -4);
        Rotation current = new Rotation(0, 0);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb);

        assertEquals(0, delta.xRot(), EPSILON);
        assertEquals(180 - Math.toDegrees(Math.atan2(0.3, 4)), Math.abs(delta.yRot()), EPSILON);
        assertMinimal(ORIGIN, current, bb, delta);
    }

    @Test
    public void randomCases() {
        Random random = new Random(12345);
        int nonZeroCases = 0;
        for (int i = 0; i < 200; i++) {
            Vec3 position = new Vec3(random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2);
            Vec3 center = new Vec3(random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6);
            AABB bb = AABB.ofSize(center, 0.1 + random.nextDouble() * 2, 0.1 + random.nextDouble() * 2, 0.1 + random.nextDouble() * 2);
            Rotation current = new Rotation(random.nextFloat() * 180 - 90, random.nextFloat() * 360 - 180);

            Rotation delta = DeltaRotationCalculator.calculate(position, direction(current), bb);

            if (bb.contains(position) || hits(position, direction(current), bb)) {
                assertZero(delta);
            } else {
                nonZeroCases++;
                assertMinimal(position, current, bb, delta);
            }
        }

        assertTrue(nonZeroCases > 150);
    }

    @Test
    public void limitsDontChangeResultWhenUnconstrainedMinimumFits() {
        AABB bb = new AABB(-3, 1.5, 3, -2, 2.5, 4);
        Rotation current = new Rotation(5, 10);

        Rotation unconstrained = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb);
        Rotation limited = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb, new RotationLimits(90, 90));

        assertEquals(unconstrained, limited);
    }

    @Test
    public void nullLimitsSameAsUnconstrained() {
        AABB bb = new AABB(-3, 1.5, 3, -2, 2.5, 4);
        Rotation current = new Rotation(5, 10);

        assertEquals(
                DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb),
                DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb, null));
    }

    @Test
    public void zeroWithLimitsWhenLookingThroughBox() {
        AABB bb = new AABB(-0.3, -0.9, 4, 0.3, 0.9, 4.6);

        assertEquals(Rotation.ZERO, DeltaRotationCalculator.calculate(ORIGIN, direction(0, 0), bb, new RotationLimits(0, 0)));
    }

    @Test
    public void nullWhenOutsideLimits() {
        AABB bb = new AABB(-0.3, -0.9, -4.6, 0.3, 0.9, -4);

        assertNull(DeltaRotationCalculator.calculate(ORIGIN, direction(0, 0), bb, new RotationLimits(90, 170)));
    }

    @Test
    public void findsCrossingWithLimitWhenUnconstrainedMinimumExceedsIt() {
        // long thin box above: closest point is straight up at xRot=-45, but the farther along X, the smaller xRot is needed
        AABB bb = new AABB(-5, 1, 0.9, 5, 2, 1);
        Rotation current = Rotation.ZERO;
        RotationLimits limits = new RotationLimits(40, 70);

        Rotation unconstrained = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb);
        assertEquals(-45, unconstrained.xRot(), EPSILON);
        assertEquals(0, unconstrained.yRot(), EPSILON);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb, limits);

        assertNotNull(delta);
        assertEquals(-40, delta.xRot(), EPSILON);
        // xRot=-40 is reached at x = sqrt(1 / tan(40)^2 - 1)
        double x = Math.sqrt(1 / Math.pow(Math.tan(Math.toRadians(40)), 2) - 1);
        assertEquals(Math.toDegrees(Math.atan(x)), Math.abs(delta.yRot()), EPSILON);
        assertMinimal(ORIGIN, current, bb, delta, limits);
    }

    @Test
    public void wideTargetAboveWithLimits() {
        Vec3 eye = new Vec3(0.5, -1, 3.5);
        AABB bb = new AABB(-3, 0, 4.2, 4, 1.8, 4.8);
        Rotation current = Rotation.ZERO;
        RotationLimits limits = new RotationLimits(38, 60);

        Rotation delta = DeltaRotationCalculator.calculate(eye, direction(current), bb, limits);

        assertNotNull(delta);
        assertMinimal(eye, current, bb, delta, limits);
    }

    @Test
    public void zeroXRotLimit() {
        // box to the east, reachable with yRot change only
        AABB bb = new AABB(2, -1, 4, 3, 1, 5);
        Rotation current = Rotation.ZERO;

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb, new RotationLimits(0, 30));

        assertNotNull(delta);
        assertEquals(0, delta.xRot());
        assertEquals(-Math.toDegrees(Math.atan2(2, 5)), delta.yRot(), EPSILON);
    }

    @Test
    public void zeroYRotLimit() {
        // box right above, unconstrained minimum rotates towards box corner on both axes;
        // with yRot fixed, no edge sample is within limits, so result comes from limit line crossing
        AABB bb = new AABB(-1, 3, -1, 1, 4, 1);
        Rotation current = new Rotation(0, 30);
        RotationLimits limits = new RotationLimits(90, 0);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb, limits);

        assertNotNull(delta);
        assertEquals(0, delta.yRot());
        // along yRot=30 ray reaches bottom face edge z=1 at horizontal distance 1 / cos(30)
        assertEquals(-Math.toDegrees(Math.atan(3 * Math.cos(Math.toRadians(30)))), delta.xRot(), EPSILON);
        assertMinimal(ORIGIN, current, bb, delta, limits);
    }

    @Test
    public void staysWithinXRotRange() {
        // looking almost straight up, box is behind and above
        AABB bb = new AABB(-0.5, 3, -2, 0.5, 4, -1);
        Rotation current = new Rotation(-85, 0);
        RotationLimits limits = new RotationLimits(180, 180);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, direction(current), bb, limits);

        assertNotNull(delta);
        assertTrue(current.xRot() + delta.xRot() >= -90);
        assertMinimal(ORIGIN, current, bb, delta, limits);
    }

    @Test
    public void randomCasesWithLimits() {
        Random random = new Random(54321);
        int nonZeroCases = 0;
        int nullCases = 0;
        for (int i = 0; i < 200; i++) {
            Vec3 position = new Vec3(random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2);
            Vec3 center = new Vec3(random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6);
            AABB bb = AABB.ofSize(center, 0.1 + random.nextDouble() * 2, 0.1 + random.nextDouble() * 2, 0.1 + random.nextDouble() * 2);
            Rotation current = new Rotation(random.nextFloat() * 180 - 90, random.nextFloat() * 360 - 180);
            RotationLimits limits = new RotationLimits(random.nextDouble() * 60, random.nextDouble() * 120);

            Rotation delta = DeltaRotationCalculator.calculate(position, direction(current), bb, limits);

            if (bb.contains(position) || hits(position, direction(current), bb)) {
                assertEquals(Rotation.ZERO, delta);
            } else if (delta == null) {
                nullCases++;
                assertNoHitsWithin(position, current, bb, limits);
            } else {
                nonZeroCases++;
                assertMinimal(position, current, bb, delta, limits);
            }
        }

        assertTrue(nonZeroCases >= 20, "Non-zero cases: " + nonZeroCases);
        assertTrue(nullCases >= 20, "Null cases: " + nullCases);
    }

    @Test
    public void limitsAroundCenterClosestPointInsideFace() {
        // wide box in front covering yRot from ~18 to ~53; from=0 misses it, center=30 with limits 5
        // closest allowed rotation is on the limits rectangle side, in the middle of the box face, not on box edges
        AABB bb = new AABB(-4, -1, 3, -1, 1, 3.5);
        Rotation from = Rotation.ZERO;
        Rotation center = new Rotation(0, 30);
        RotationLimits limits = new RotationLimits(5, 5);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, from, bb, center, limits);

        assertNotNull(delta);
        assertEquals(0, delta.xRot(), EPSILON);
        assertEquals(25, delta.yRot(), EPSILON);
        assertMinimalFrom(ORIGIN, from, center, bb, delta, limits);
    }

    @Test
    public void limitsAroundCenterAcrossYRotSeam() {
        // box to the north covering yRot from ~149 to ~216; limits rectangle is [140, 200], crossing 180
        // from=-150 (210) hits the box, but is outside limits, closest allowed rotation is 200 (-160)
        AABB bb = new AABB(-1.8, -1, -3.5, 2.2, 1, -3);
        Rotation from = new Rotation(0, -150);
        Rotation center = new Rotation(0, 170);
        RotationLimits limits = new RotationLimits(10, 30);

        Rotation delta = DeltaRotationCalculator.calculate(ORIGIN, from, bb, center, limits);

        assertNotNull(delta);
        assertEquals(0, delta.xRot(), EPSILON);
        assertEquals(-10, delta.yRot(), EPSILON);
        assertMinimalFrom(ORIGIN, from, center, bb, delta, limits);
    }

    @Test
    public void zeroWhenFromHitsAndWithinLimitsAroundCenter() {
        AABB bb = new AABB(-1, -1, 4, 1, 1, 5);
        RotationLimits limits = new RotationLimits(10, 10);

        assertEquals(Rotation.ZERO, DeltaRotationCalculator.calculate(ORIGIN, Rotation.ZERO, bb, new Rotation(5, 5), limits));
    }

    @Test
    public void nullWhenNothingWithinLimitsAroundCenter() {
        // from hits the box, but box is far from center
        AABB bb = new AABB(-1, -1, 4, 1, 1, 5);
        RotationLimits limits = new RotationLimits(10, 10);

        assertNull(DeltaRotationCalculator.calculate(ORIGIN, Rotation.ZERO, bb, new Rotation(0, 90), limits));
    }

    @Test
    public void randomCasesWithLimitsAroundCenter() {
        Random random = new Random(98765);
        int zeroCases = 0;
        int nonZeroCases = 0;
        int nullCases = 0;
        for (int i = 0; i < 200; i++) {
            Vec3 position = new Vec3(random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2);
            Vec3 boxCenter = new Vec3(random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6);
            AABB bb = AABB.ofSize(boxCenter, 0.1 + random.nextDouble() * 4, 0.1 + random.nextDouble() * 4, 0.1 + random.nextDouble() * 4);
            Rotation center = new Rotation(random.nextFloat() * 180 - 90, random.nextFloat() * 360 - 180);
            Rotation from = new Rotation(
                    Math.clamp(center.xRot() + random.nextFloat() * 80 - 40, -90, 90),
                    center.yRot() + random.nextFloat() * 120 - 60);
            RotationLimits limits = new RotationLimits(random.nextDouble() * 60, random.nextDouble() * 120);

            Rotation delta = DeltaRotationCalculator.calculate(position, from, bb, center, limits);

            if (delta == null) {
                nullCases++;
                assertNoHitsWithin(position, center, bb, limits);
            } else if (delta.equals(Rotation.ZERO)) {
                zeroCases++;
                assertTrue(DeltaRotationCalculator.hits(position, from, bb));
                assertWithin(from, center, limits);
            } else {
                nonZeroCases++;
                assertMinimalFrom(position, from, center, bb, delta, limits);
            }
        }

        assertTrue(zeroCases >= 3, "Zero cases: " + zeroCases);
        assertTrue(nonZeroCases >= 20, "Non-zero cases: " + nonZeroCases);
        assertTrue(nullCases >= 20, "Null cases: " + nullCases);
    }

    private static void assertWithin(Rotation rotation, Rotation center, RotationLimits limits) {
        double dx = rotation.xRot() - center.xRot();
        double dy = Mth.wrapDegrees((double) rotation.yRot() - center.yRot());
        assertTrue(
                Math.abs(dx) <= limits.xRotDelta() && Math.abs(dy) <= limits.yRotDelta(),
                "Rotation (" + rotation.xRot() + ", " + rotation.yRot() + ") is outside limits around (" + center.xRot() + ", " + center.yRot() + ")");
    }

    // checks that rotating from by delta hits the box within limits around center, and no rotation within limits closer to from hits it
    private static void assertMinimalFrom(Vec3 position, Rotation from, Rotation center, AABB bb, Rotation delta, RotationLimits limits) {
        assertTrue(Math.abs(delta.yRot()) <= 180);
        double xRot = from.xRot() + delta.xRot();
        double yRot = from.yRot() + delta.yRot();
        assertWithin(new Rotation((float) xRot, (float) yRot), center, limits);
        assertTrue(xRot >= -90 - EPSILON && xRot <= 90 + EPSILON);
        assertTrue(hits(position, direction(xRot, yRot), bb.inflate(1e-4)), "Rotated direction doesn't hit the box");

        double radius = Math.sqrt(delta.xRot() * delta.xRot() + delta.yRot() * delta.yRot());
        double limit = radius - EPSILON;
        int steps = 150;
        for (int i = -steps; i <= steps; i++) {
            for (int j = -steps; j <= steps; j++) {
                double x = center.xRot() + limits.xRotDelta() * i / steps;
                double y = center.yRot() + limits.yRotDelta() * j / steps;
                if (x < -90 || x > 90) {
                    continue;
                }

                double dx = x - from.xRot();
                double dy = Mth.wrapDegrees(y - from.yRot());
                if (limit <= 0 || dx * dx + dy * dy > limit * limit) {
                    continue;
                }

                assertFalse(
                        hits(position, direction(x, y), bb),
                        "Found smaller rotation delta (" + dx + ", " + dy + ") than (" + delta.xRot() + ", " + delta.yRot() + ")");
            }
        }
    }

    private static void assertZero(Rotation rotation) {
        assertEquals(0, rotation.xRot());
        assertEquals(0, rotation.yRot());
    }

    // checks that no rotation within limits hits the box, using grid
    private static void assertNoHitsWithin(Vec3 position, Rotation current, AABB bb, RotationLimits limits) {
        int steps = 100;
        for (int i = -steps; i <= steps; i++) {
            for (int j = -steps; j <= steps; j++) {
                double dx = limits.xRotDelta() * i / steps;
                double dy = limits.yRotDelta() * j / steps;
                double x = current.xRot() + dx;
                if (x < -90 || x > 90) {
                    continue;
                }

                assertFalse(
                        hits(position, direction(x, current.yRot() + dy), bb),
                        "Found rotation delta (" + dx + ", " + dy + ") within limits");
            }
        }
    }

    private static void assertMinimal(Vec3 position, Rotation current, AABB bb, Rotation delta) {
        assertMinimal(position, current, bb, delta, null);
    }

    // checks that rotating by delta hits the box, and no smaller rotation within limits hits it
    private static void assertMinimal(Vec3 position, Rotation current, AABB bb, Rotation delta, @Nullable RotationLimits limits) {
        if (limits != null) {
            assertTrue(limits.contains(delta), "Delta (" + delta.xRot() + ", " + delta.yRot() + ") is outside limits");
        }
        assertTrue(Math.abs(delta.yRot()) <= 180);
        double xRot = current.xRot() + delta.xRot();
        double yRot = current.yRot() + delta.yRot();
        assertTrue(xRot >= -90 - EPSILON && xRot <= 90 + EPSILON);
        assertTrue(hits(position, direction(xRot, yRot), bb.inflate(1e-4)), "Rotated direction doesn't hit the box");

        double radius = Math.sqrt(delta.xRot() * delta.xRot() + delta.yRot() * delta.yRot());
        assertTrue(radius > 0);
        double limit = radius - EPSILON;
        int steps = 100;
        for (int i = -steps; i <= steps; i++) {
            for (int j = -steps; j <= steps; j++) {
                double dx = radius * i / steps;
                double dy = radius * j / steps;
                if (dx * dx + dy * dy > limit * limit) {
                    continue;
                }
                if (limits != null && (Math.abs(dx) > limits.xRotDelta() || Math.abs(dy) > limits.yRotDelta())) {
                    continue;
                }

                double x = current.xRot() + dx;
                if (x < -90 || x > 90) {
                    continue;
                }

                assertFalse(
                        hits(position, direction(x, current.yRot() + dy), bb),
                        "Found smaller rotation delta (" + dx + ", " + dy + ") than (" + delta.xRot() + ", " + delta.yRot() + ")");
            }
        }
    }

    private static boolean hits(Vec3 position, Vec3 direction, AABB bb) {
        return bb.clip(position, position.add(direction.scale(100))).isPresent();
    }

    private static Vec3 direction(Rotation rotation) {
        return direction(rotation.xRot(), rotation.yRot());
    }

    // same as Entity.calculateViewVector, but with double precision
    private static Vec3 direction(double xRot, double yRot) {
        double x = Math.toRadians(xRot);
        double y = Math.toRadians(-yRot);
        return new Vec3(Math.sin(y) * Math.cos(x), -Math.sin(x), Math.cos(y) * Math.cos(x));
    }
}