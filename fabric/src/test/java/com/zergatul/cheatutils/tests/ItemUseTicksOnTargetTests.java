package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.calculators.ItemUseTicksOnTarget;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ItemUseTicksOnTargetTests {

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void countsEqualTargetsCreatedEachTick() {
        ItemUseTicksOnTarget ticks = new ItemUseTicksOnTarget();

        assertEquals(0, ticks.update(target(Direction.UP, null)));
        assertEquals(1, ticks.update(target(Direction.UP, null)));
        assertEquals(2, ticks.update(target(Direction.UP, null)));
    }

    @Test
    public void ignoresHitLocation() {
        ItemUseTicksOnTarget ticks = new ItemUseTicksOnTarget();
        BlockPos pos = new BlockPos(0, 1, 0);

        ticks.update(new ItemUseTarget(pos, new BlockHitResult(new Vec3(0.5, 1, 0.5), Direction.UP, pos.below(), false), null));
        assertEquals(1, ticks.update(new ItemUseTarget(pos, new BlockHitResult(new Vec3(0.3, 1, 0.7), Direction.UP, pos.below(), false), null)));
    }

    @Test
    public void resetsOnMiss() {
        ItemUseTicksOnTarget ticks = new ItemUseTicksOnTarget();

        ticks.update(target(Direction.UP, null));
        ticks.update(target(Direction.UP, null));
        assertEquals(0, ticks.update(null));
        assertEquals(0, ticks.update(target(Direction.UP, null)));
    }

    @Test
    public void resetsOnFaceChange() {
        ItemUseTicksOnTarget ticks = new ItemUseTicksOnTarget();

        ticks.update(target(Direction.UP, null));
        ticks.update(target(Direction.UP, null));
        assertEquals(0, ticks.update(target(Direction.EAST, null)));
    }

    @Test
    public void resetsOnRotationRequirementChange() {
        ItemUseTicksOnTarget ticks = new ItemUseTicksOnTarget();

        ticks.update(target(Direction.UP, new RotationRequirement.Looking(Direction.EAST)));
        ticks.update(target(Direction.UP, new RotationRequirement.Looking(Direction.EAST)));
        assertEquals(2, ticks.update(target(Direction.UP, new RotationRequirement.Looking(Direction.EAST))));
        assertEquals(0, ticks.update(target(Direction.UP, new RotationRequirement.Looking(Direction.NORTH))));
    }

    private static ItemUseTarget target(Direction face, @Nullable RotationRequirement rotation) {
        BlockPos pos = new BlockPos(0, 1, 0);
        BlockPos clicked = pos.relative(face.getOpposite());
        Vec3 location = Vec3.atCenterOf(clicked).relative(face, 0.5);
        return new ItemUseTarget(pos, new BlockHitResult(location, face, clicked, false), rotation);
    }
}