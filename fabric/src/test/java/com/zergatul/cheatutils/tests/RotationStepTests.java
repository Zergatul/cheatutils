package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.RotationStep;
import com.zergatul.cheatutils.utils.Rotation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class RotationStepTests {

    private static final double EPSILON = 1e-4;

    @Test
    public void clampsEachAxis() {
        Rotation next = RotationStep.step(Rotation.ZERO, new Rotation(10, -50), 5, 20);

        assertRotation(5, -20, next);
    }

    @Test
    public void axisWithinStepReachesTarget() {
        Rotation next = RotationStep.step(Rotation.ZERO, new Rotation(3, -50), 5, 20);

        assertRotation(3, -20, next);
    }

    @Test
    public void returnsExactTargetWhenReachable() {
        Rotation to = new Rotation(3.3f, -4.7f);

        assertSame(to, RotationStep.step(new Rotation(1, 1), to, 5, 6));
    }

    @Test
    public void holdsWhenAlreadyAtTarget() {
        Rotation rotation = new Rotation(10, 20);

        assertEquals(rotation, RotationStep.step(rotation, rotation, 5, 5));
    }

    @Test
    public void yRotMovesShortestWayAcrossSeam() {
        Rotation next = RotationStep.step(new Rotation(0, 170), new Rotation(0, -170), 5, 5);

        assertRotation(0, 175, next);
    }

    @Test
    public void reachesTargetWithDifferentTurn() {
        // target is the same direction one turn away, it is within step
        Rotation to = new Rotation(0, 362);

        assertSame(to, RotationStep.step(new Rotation(0, 0), to, 5, 5));
    }

    @Test
    public void sameTurnMovesToReferenceTurn() {
        assertRotation(0, 730, RotationStep.sameTurn(new Rotation(0, 10), new Rotation(0, 725)));
        assertRotation(0, 10, RotationStep.sameTurn(new Rotation(0, 370), new Rotation(0, 0)));
        assertRotation(0, -190, RotationStep.sameTurn(new Rotation(0, 170), new Rotation(0, -180)));
    }

    @Test
    public void sameTurnKeepsRotationWithinTurn() {
        Rotation rotation = new Rotation(12.5f, 1000.25f);

        assertSame(rotation, RotationStep.sameTurn(rotation, new Rotation(0, 900)));
    }

    @Test
    public void deltaWrapsYRot() {
        assertRotation(-5, 20, RotationStep.delta(new Rotation(5, 350), new Rotation(0, 10)));
        assertRotation(0, -20, RotationStep.delta(new Rotation(0, 10), new Rotation(0, 710)));
    }

    @Test
    public void returnsToClientWithoutJump() {
        // server rotation returns to client rotation step by step, and ends exactly at client rotation
        Rotation client = new Rotation(-20, 725);
        Rotation server = RotationStep.sameTurn(new Rotation(40, -100), client);
        for (int i = 0; i < 100 && !server.equals(client); i++) {
            Rotation next = RotationStep.sameTurn(RotationStep.step(server, client, 7, 9), client);
            Rotation delta = RotationStep.delta(server, next);
            assertTrue(Math.abs(delta.xRot()) <= 7 + EPSILON);
            assertTrue(Math.abs(delta.yRot()) <= 9 + EPSILON);
            // raw yRot values should be close as well, so server doesn't see full turn
            assertTrue(Math.abs(next.yRot() - server.yRot()) <= 9 + EPSILON);
            server = next;
        }

        assertEquals(client, server);
    }

    @Test
    public void followKeepsUpWithFastRotationWhenInSync() {
        // server rotation was synced with client, player rotates much faster than step
        Rotation previous = new Rotation(-12.345f, 1234.567f);
        Rotation client = new Rotation(37.891f, 1311.113f);

        assertSame(client, RotationStep.follow(previous, client, previous, 1, 1));
    }

    @Test
    public void followKeepsUpAcrossSeam() {
        Rotation previous = new Rotation(0, 170.3f);
        Rotation client = new Rotation(0, 205.7f);

        assertSame(client, RotationStep.follow(previous, client, previous, 1, 1));
    }

    @Test
    public void followClosesGapWithStepWhenPlayerDoesNotRotate() {
        Rotation client = new Rotation(0, 0);

        assertRotation(-5, 10, RotationStep.follow(new Rotation(-20, 30), client, client, 15, 20));
    }

    @Test
    public void followAddsPlayerRotationToStep() {
        // gap is 30 on each axis, player rotated 4 on xRot and 7 on yRot away from server rotation
        Rotation previous = new Rotation(0, 0);
        Rotation client = new Rotation(-4, -7);
        Rotation server = new Rotation(26, 23);

        assertRotation(26 - 9, 23 - 12, RotationStep.follow(server, client, previous, 5, 5));
    }

    @Test
    public void followDoesNotFallBehindWhenPlayerKeepsRotating() {
        Rotation server = new Rotation(0, 30);
        Rotation client = new Rotation(0, 0);
        for (int i = 0; i < 50; i++) {
            Rotation previous = client;
            client = new Rotation(0, client.yRot() - 25);
            Rotation next = RotationStep.sameTurn(RotationStep.follow(server, client, previous, 2, 2), client);
            double gap = Math.abs(RotationStep.delta(next, client).yRot());
            double previousGap = Math.abs(RotationStep.delta(server, previous).yRot());
            assertTrue(gap <= Math.max(0, previousGap - 2) + EPSILON, "gap: " + gap + ", previous gap: " + previousGap);
            server = next;
        }

        assertEquals(client, server);
    }

    private static void assertRotation(double xRot, double yRot, Rotation actual) {
        assertEquals(xRot, actual.xRot(), EPSILON);
        assertEquals(yRot, actual.yRot(), EPSILON);
    }
}