package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.DeltaRotationCalculator;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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

    private static void assertZero(Rotation rotation) {
        assertEquals(0, rotation.xRot());
        assertEquals(0, rotation.yRot());
    }

    // checks that rotating by delta hits the box, and no smaller rotation hits it
    private static void assertMinimal(Vec3 position, Rotation current, AABB bb, Rotation delta) {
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