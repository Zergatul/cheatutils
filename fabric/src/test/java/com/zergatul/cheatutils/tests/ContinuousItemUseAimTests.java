package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.blocks.itemuse.HitArea;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.calculators.DeltaRotationCalculator;
import com.zergatul.cheatutils.calculators.ContinuousItemUseCalculator;
import com.zergatul.cheatutils.calculators.HitAreaAimCalculator;
import com.zergatul.cheatutils.calculators.ItemUseAim;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ContinuousItemUseAimTests {

    private static final Vec3 EYE = new Vec3(0.5, 1.62, 0.5);
    // place block at (0, 0, 2) against north face of the block at (0, 0, 3), south of the eye
    private static final BlockPos POS = new BlockPos(0, 0, 2);
    private static final BlockPos SUPPORT = new BlockPos(0, 0, 3);
    private static final Rotation LOOKING_EAST = new Rotation(0, -90);
    private static final double STEP = 10;

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void stepsTowardsTarget() {
        Setup setup = new Setup();

        ItemUseAim aim = setup.aim(target(null), EYE, LOOKING_EAST, STEP);

        Rotation rotation = assertInstanceOf(ItemUseAim.Aiming.class, aim).rotation();
        // target is south (yRot 0), yRot moves by full step, xRot by at most step
        assertEquals(-80, rotation.yRot(), 1e-4);
        assertTrue(rotation.xRot() > 0 && rotation.xRot() <= STEP);
    }

    @Test
    public void onTargetWhenReachableInOneStep() {
        Setup setup = new Setup();
        ItemUseTarget target = target(null);

        ItemUseAim aim = setup.aim(target, EYE, LOOKING_EAST, 180);

        assertOnTarget(target, EYE, assertInstanceOf(ItemUseAim.OnTarget.class, aim));
    }

    @Test
    public void reachesTargetAndStaysOnIt() {
        Setup setup = new Setup();
        ItemUseTarget target = target(null);

        ItemUseAim.OnTarget onTarget = run(setup, target, EYE, LOOKING_EAST);

        // rotation already on target doesn't move
        Rotation reached = onTarget.rotation();
        assertNotNull(reached);
        ItemUseAim next = setup.aim(target, EYE, reached, STEP);
        assertEquals(reached, assertInstanceOf(ItemUseAim.OnTarget.class, next).rotation());
    }

    @Test
    public void reachesTargetWithRotationRequirement() {
        Setup setup = new Setup();
        Vec3 eye = new Vec3(-2, 1.62, 0.5);
        RotationRequirement requirement = new RotationRequirement.Horizontal(Direction.EAST);
        ItemUseTarget target = target(requirement);

        ItemUseAim.OnTarget onTarget = run(setup, target, eye, new Rotation(0, 90));

        assertNotNull(onTarget.rotation());
        assertTrue(requirement.isSatisfied(onTarget.rotation()));
    }

    @Test
    public void impossibleWhenSearchFindsNothing() {
        Setup setup = new Setup();
        setup.level.box(-1, 0, 1, 1, 2, 1, Blocks.STONE);

        assertSame(ItemUseAim.IMPOSSIBLE, setup.aim(target(null), EYE, LOOKING_EAST, STEP));
    }

    /** Steps until on target, every Aiming step changes rotation by at most {@link #STEP} */
    private static ItemUseAim.OnTarget run(Setup setup, ItemUseTarget target, Vec3 eye, Rotation from) {
        Rotation rotation = from;
        for (int i = 0; i < 30; i++) {
            ItemUseAim aim = setup.aim(target, eye, rotation, STEP);
            if (aim instanceof ItemUseAim.OnTarget onTarget) {
                assertOnTarget(target, eye, onTarget);
                return onTarget;
            }

            Rotation next = assertInstanceOf(ItemUseAim.Aiming.class, aim).rotation();
            assertTrue(Math.abs(next.xRot() - rotation.xRot()) <= STEP + 1e-4);
            assertTrue(Math.abs(Mth.wrapDegrees(next.yRot() - rotation.yRot())) <= STEP + 1e-4);
            rotation = next;
        }
        return fail("Target is not reached");
    }

    private static ItemUseTarget target(@Nullable RotationRequirement requirement) {
        return new ItemUseTarget(POS, SUPPORT, HitArea.of(new AABB(SUPPORT), Direction.NORTH, true), requirement);
    }

    private static void assertOnTarget(ItemUseTarget target, Vec3 eye, ItemUseAim.OnTarget onTarget) {
        Rotation rotation = onTarget.rotation();
        assertNotNull(rotation);
        assertEquals(target.clicked(), onTarget.hit().getBlockPos());
        assertEquals(target.area().face(), onTarget.hit().getDirection());
        Vec3 clip = target.area().clip(eye, DeltaRotationCalculator.viewVector(rotation));
        assertNotNull(clip);
        assertTrue(clip.distanceTo(onTarget.hit().getLocation()) < 1e-4);
    }

    private static class Setup {

        final MockLevel level = MockLevel.create();
        final MockPlayer player;

        Setup() {
            level.block(SUPPORT.getX(), SUPPORT.getY(), SUPPORT.getZ(), Blocks.STONE);
            player = new MockPlayer(level, "Tester");
            player.setPos(0.5, 0, 0.5);
            level.addFreshEntity(player);
        }

        ItemUseAim aim(ItemUseTarget target, Vec3 eye, Rotation from, double step) {
            // line of sight on, no limits; client rotation is the same as from, like in visible mode
            HitAreaAimCalculator calculator = new HitAreaAimCalculator(level, null, true);
            return ContinuousItemUseCalculator.aim(calculator, player, eye, target, from, from, step, step);
        }
    }
}