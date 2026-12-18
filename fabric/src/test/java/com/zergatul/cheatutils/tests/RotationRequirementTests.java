package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class RotationRequirementTests {

    // float noise is much smaller, applied to both axes at once it must stay within RotationRequirement.MARGIN
    private static final float PERTURBATION = 1;

    @Test
    public void lookingSatisfiedOnlyWithMarginFromVanillaBoundaries() {
        for (Direction direction : Direction.values()) {
            RotationRequirement requirement = new RotationRequirement.Looking(direction);
            int satisfied = 0;
            for (Rotation rotation : grid()) {
                if (!requirement.isSatisfied(rotation)) {
                    continue;
                }
                satisfied++;
                for (Rotation perturbed : perturb(rotation)) {
                    // Rotation.nearestDirection is a copy of Direction.orderedByNearest()[0] used by BlockPlaceContext
                    assertEquals(direction, Rotation.nearestDirection(perturbed.xRot(), perturbed.yRot()), () -> direction + " " + rotation + " -> " + perturbed);
                }
            }
            assertTrue(satisfied > 0);
        }
    }

    @Test
    public void lookingVerticalDoesNotDependOnYaw() {
        // server uses stale yHeadRot, vertical requirement must not depend on it
        for (Direction direction : new Direction[] { Direction.UP, Direction.DOWN }) {
            RotationRequirement requirement = new RotationRequirement.Looking(direction);
            for (Rotation rotation : grid()) {
                if (requirement.isSatisfied(rotation)) {
                    for (float yRot = -180; yRot < 180; yRot += 7.3f) {
                        assertEquals(direction, Rotation.nearestDirection(rotation.xRot(), yRot));
                    }
                }
            }
        }
    }

    @Test
    public void horizontalSatisfiedOnlyWithMarginFromVanillaBoundaries() {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            RotationRequirement requirement = new RotationRequirement.Horizontal(direction);
            int satisfied = 0;
            for (Rotation rotation : grid()) {
                if (!requirement.isSatisfied(rotation)) {
                    continue;
                }
                satisfied++;
                for (Rotation perturbed : perturb(rotation)) {
                    assertEquals(direction, Direction.fromYRot(perturbed.yRot()), () -> direction + " " + rotation + " -> " + perturbed);
                }
            }
            assertTrue(satisfied > 0);
        }
    }

    @Test
    public void closestSatisfiesRequirement() {
        for (Direction direction : Direction.values()) {
            assertClosest(new RotationRequirement.Looking(direction));
            if (direction.getAxis().isHorizontal()) {
                assertClosest(new RotationRequirement.Horizontal(direction));
            }
        }
    }

    @Test
    public void closestKeepsSatisfyingRotation() {
        assertEquals(new Rotation(10, 100), new RotationRequirement.Looking(Direction.WEST).closest(new Rotation(10, 100)));
        assertEquals(new Rotation(60, 100), new RotationRequirement.Looking(Direction.DOWN).closest(new Rotation(60, 100)));
        assertEquals(new Rotation(10, -170), new RotationRequirement.Horizontal(Direction.NORTH).closest(new Rotation(10, -170)));
    }

    @Test
    public void closestChangesOnlyNeededAxis() {
        // looking at the floor, need to look up: only xRot changes
        assertEquals(new Rotation(-47, 30), new RotationRequirement.Looking(Direction.UP).closest(new Rotation(80, 30)));
        // looking south, need east: yRot moves to the nearest edge of east sector (south = 0, east = -90)
        Rotation east = new RotationRequirement.Horizontal(Direction.EAST).closest(new Rotation(0, 0));
        assertEquals(0, east.xRot());
        assertEquals(-47, east.yRot(), 0.02);
    }

    private static void assertClosest(RotationRequirement requirement) {
        for (Rotation from : grid()) {
            Rotation closest = requirement.closest(from);
            assertTrue(requirement.isSatisfied(closest), () -> requirement + " " + from + " -> " + closest);
        }
    }

    private static Iterable<Rotation> grid() {
        java.util.List<Rotation> list = new java.util.ArrayList<>();
        for (float xRot = -90; xRot <= 90; xRot += 1.3f) {
            for (float yRot = -400; yRot <= 400; yRot += 1.7f) {
                list.add(new Rotation(xRot, yRot));
            }
        }
        return list;
    }

    private static Rotation[] perturb(Rotation rotation) {
        return new Rotation[] {
                rotation,
                rotation.addXRot(PERTURBATION),
                rotation.addXRot(-PERTURBATION),
                rotation.addYRot(PERTURBATION),
                rotation.addYRot(-PERTURBATION),
                rotation.addXRot(PERTURBATION).addYRot(PERTURBATION),
                rotation.addXRot(-PERTURBATION).addYRot(-PERTURBATION),
        };
    }
}