package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.DeltaRotationCalculator;
import com.zergatul.cheatutils.calculators.LineOfSightRotationCalculator;
import com.zergatul.cheatutils.calculators.RotationLimits;
import com.zergatul.cheatutils.calculators.RayCastCalculator;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import com.zergatul.cheatutils.utils.Rotation;
import com.zergatul.cheatutils.utils.RotationUtils;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Iterator;

import static org.junit.jupiter.api.Assertions.*;

public class LineOfSightRotationCalculatorTests {

    private static final Vec3 EYE = new Vec3(0.5, 1.62, 0.5);
    private static final double RANGE = 6;

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void zeroWhenAlreadyAimed() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        Rotation current = RotationUtils.getRotation(EYE, target.getBoundingBox().getCenter());

        Rotation delta = calculate(level, player, EYE, current, target, RANGE, null);

        assertEquals(Rotation.ZERO, delta);
    }

    @Test
    public void usesMinimalRotationWhenNotObstructed() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        Rotation current = new Rotation(0, -30);

        Rotation delta = calculate(level, player, EYE, current, target, RANGE, null);

        Rotation expected = DeltaRotationCalculator.calculate(
                EYE,
                current,
                target.getBoundingBox().deflate(0.015625),
                current,
                null);
        assertEquals(expected, delta);
        assertPicks(level, player, EYE, current, delta, target, RANGE);
    }

    @Test
    public void nullWhenBehindWall() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        level.box(-3, 0, 2, 3, 3, 2, Blocks.STONE);
        Rotation current = RotationUtils.getRotation(EYE, target.getBoundingBox().getCenter());

        assertNull(calculate(level, player, EYE, current, target, RANGE, null));
    }

    @Test
    public void findsVisiblePartWhenMinimalRotationIsObstructed() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        // blocks upper part of the target, only legs are visible
        level.block(0, 1, 3, Blocks.STONE);
        Rotation current = RotationUtils.getRotation(EYE, new Vec3(1.5, 1.62, 4.5));

        Rotation delta = calculate(level, player, EYE, current, target, RANGE, null);

        assertNotNull(delta);
        Rotation unobstructed = DeltaRotationCalculator.calculate(
                EYE,
                Entity.calculateViewVector(current.xRot(), current.yRot()),
                target.getBoundingBox().deflate(0.015625));
        assertTrue(delta.xRot() > 5, "Should look down, xRot delta: " + delta.xRot());
        assertTrue(lengthSqr(delta) > lengthSqr(unobstructed));
        assertPicks(level, player, EYE, current, delta, target, RANGE);
    }

    @Test
    public void nullWhenVisiblePartIsOutOfRange() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        // same as above, legs are visible but farther than range, while bounding box distance is within range
        level.block(0, 1, 3, Blocks.STONE);
        Rotation current = RotationUtils.getRotation(EYE, new Vec3(1.5, 1.62, 4.5));
        double range = 3.75;
        assertTrue(target.getBoundingBox().distanceToSqr(EYE) < range * range);

        assertNull(calculate(level, player, EYE, current, target, range, null));
    }

    @Test
    public void findsRotationWithinLimitsWhenMinimalRotationExceedsThem() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 100.5, 100.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        // wide target right above the eye: the farther along X, the smaller xRot is needed to hit the bottom face
        target.setBoundingBox(new AABB(-3, 0, 4.2, 4, 1.8, 4.8));
        Vec3 eye = new Vec3(0.5, -1, 3.5);
        Rotation current = Rotation.ZERO;
        RotationLimits limits = new RotationLimits(38, 60);

        Rotation unobstructed = DeltaRotationCalculator.calculate(
                eye,
                Entity.calculateViewVector(current.xRot(), current.yRot()),
                target.getBoundingBox().deflate(0.015625));
        assertTrue(Math.abs(unobstructed.xRot()) > limits.xRotDelta());
        assertTrue(Math.abs(unobstructed.yRot()) < 1);

        Rotation delta = calculate(level, player, eye, current, target, RANGE, limits);

        assertNotNull(delta);
        assertTrue(Math.abs(delta.xRot()) <= limits.xRotDelta());
        assertTrue(Math.abs(delta.yRot()) <= limits.yRotDelta());
        assertPicks(level, player, eye, current, delta, target, RANGE);
    }

    @Test
    public void nullWhenNoRotationWithinLimits() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        Rotation current = new Rotation(0, 90);

        assertNull(calculate(level, player, EYE, current, target, RANGE, new RotationLimits(90, 45)));
    }

    @Test
    public void nullWhenOtherEntityCoversTarget() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        MockPlayer blocker = addPlayer(level, 0.5, 2.5);
        blocker.setBoundingBox(new AABB(-5, -5, 2.2, 6, 6, 2.8));
        Rotation current = RotationUtils.getRotation(EYE, target.getBoundingBox().getCenter());

        assertNull(calculate(level, player, EYE, current, target, RANGE, null));
    }

    @Test
    public void findsTargetThroughHoleInWall() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        level.box(-3, 0, 3, 3, 3, 3, Blocks.STONE);
        level.block(0, 0, 3, Blocks.AIR);
        // looking at the top of the target, which is behind the wall
        Rotation current = new Rotation(-30, 0);

        Rotation delta = calculate(level, player, EYE, current, target, RANGE, null);

        assertNotNull(delta);
        assertPicks(level, player, EYE, current, delta, target, RANGE);
        // only the lower part of the target is visible through the hole
        Vec3 hit = firstHit(level, player, EYE, current.add(delta), RANGE).getLocation();
        assertTrue(hit.y < 1, "Hit location: " + hit);
    }

    @Test
    public void limitsAreRelativeToCenter() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        // server rotation looks east, client rotation looks at the target
        Rotation from = new Rotation(0, -90);
        Rotation center = new Rotation(0, 0);
        RotationLimits limits = new RotationLimits(30, 30);

        assertNull(calculate(level, player, EYE, from, target, RANGE, limits));

        Rotation delta = new LineOfSightRotationCalculator(level).calculate(player, EYE, from, center, target, RANGE, limits);

        assertNotNull(delta);
        assertWithin(from.add(delta), center, limits);
        assertPicks(level, player, EYE, from, delta, target, RANGE);
    }

    @Test
    public void notZeroWhenFromPicksTargetOutsideLimits() {
        MockLevel level = MockLevel.create();
        MockPlayer player = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        // server rotation picks the target, but only the target edge is within limits around client rotation
        Rotation from = RotationUtils.getRotation(EYE, target.getBoundingBox().getCenter());
        Rotation center = new Rotation(0, 60);
        RotationLimits limits = new RotationLimits(30, 57);

        Rotation delta = new LineOfSightRotationCalculator(level).calculate(player, EYE, from, center, target, RANGE, limits);

        assertNotNull(delta);
        assertNotEquals(Rotation.ZERO, delta);
        assertTrue(delta.yRot() > 2.5 && delta.yRot() < 4.5, "yRot delta: " + delta.yRot());
        assertWithin(from.add(delta), center, limits);
        assertPicks(level, player, EYE, from, delta, target, RANGE);
    }

    private static void assertWithin(Rotation rotation, Rotation center, RotationLimits limits) {
        assertTrue(Math.abs(rotation.xRot() - center.xRot()) <= limits.xRotDelta());
        assertTrue(Math.abs(Mth.wrapDegrees(rotation.yRot() - center.yRot())) <= limits.yRotDelta());
    }

    private static @Nullable Rotation calculate(
            MockLevel level, MockPlayer player, Vec3 eye, Rotation current, Entity target, double range, @Nullable RotationLimits limits
    ) {
        return new LineOfSightRotationCalculator(level).calculate(player, eye, current, target, range, limits);
    }

    private static void assertPicks(MockLevel level, MockPlayer player, Vec3 eye, Rotation current, Rotation delta, Entity target, double range) {
        RayCastCalculator.EntityEntry entry = assertInstanceOf(
                RayCastCalculator.EntityEntry.class,
                firstHit(level, player, eye, current.add(delta), range));
        assertSame(target, entry.getEntity());
    }

    private static RayCastCalculator.Entry firstHit(MockLevel level, MockPlayer player, Vec3 eye, Rotation rotation, double range) {
        Iterator<RayCastCalculator.Entry> iterator = new RayCastCalculator(level).calculate(player, eye, rotation, range).iterator();
        assertTrue(iterator.hasNext(), "Ray doesn't hit anything");
        return iterator.next();
    }

    private static double lengthSqr(Rotation rotation) {
        return rotation.xRot() * rotation.xRot() + rotation.yRot() * rotation.yRot();
    }

    private static MockPlayer addPlayer(MockLevel level, double x, double z) {
        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(x, 0, z);
        level.addFreshEntity(player);
        return player;
    }
}