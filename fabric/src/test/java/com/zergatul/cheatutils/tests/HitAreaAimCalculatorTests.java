package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.blocks.itemuse.HitArea;
import com.zergatul.cheatutils.blocks.itemuse.HitHeight;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.calculators.DeltaRotationCalculator;
import com.zergatul.cheatutils.calculators.HitAreaAimCalculator;
import com.zergatul.cheatutils.calculators.RotationLimits;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import com.zergatul.cheatutils.utils.Rotation;
import com.zergatul.cheatutils.utils.RotationUtils;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

public class HitAreaAimCalculatorTests {

    private static final Vec3 EYE = new Vec3(0.5, 1.62, 0.5);
    // place block at (0, 0, 2) against north face of the block at (0, 0, 3)
    private static final BlockPos POS = new BlockPos(0, 0, 2);
    private static final BlockPos SUPPORT = new BlockPos(0, 0, 3);
    private static final Rotation LOOKING_EAST = new Rotation(0, -90);

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void looksAtFace() {
        Setup setup = new Setup();
        ItemUseTarget target = supportTarget(null, HitHeight.ANY);

        HitAreaAimCalculator.Aim aim = setup.search(target, EYE, LOOKING_EAST, null, true);

        assertNotNull(aim);
        assertOnTarget(target, EYE, aim);
    }

    @Test
    public void keepsRotationWhichIsOnTarget() {
        Setup setup = new Setup();
        ItemUseTarget target = supportTarget(null, HitHeight.ANY);
        Rotation from = RotationUtils.getRotation(EYE, new Vec3(0.3, 0.7, 3));

        HitAreaAimCalculator.Aim aim = setup.search(target, EYE, from, null, true);

        assertNotNull(aim);
        assertEquals(from, aim.rotation());
        assertOnTarget(target, EYE, aim);
    }

    @Test
    public void impossibleWhenEyeIsBehindFace() {
        Setup setup = new Setup();
        // top face of the block above the eyes
        BlockPos support = new BlockPos(0, 2, 2);
        ItemUseTarget target = new ItemUseTarget(support.above(), support, HitArea.of(new AABB(support), Direction.UP, true), null);

        assertNull(setup.search(target, EYE, LOOKING_EAST, null, false));
    }

    @Test
    public void lineOfSight() {
        Setup setup = new Setup();
        setup.level.box(-1, 0, 1, 1, 2, 1, Blocks.STONE);
        ItemUseTarget target = supportTarget(null, HitHeight.ANY);

        assertNull(setup.search(target, EYE, LOOKING_EAST, null, true));
        assertNotNull(setup.search(target, EYE, LOOKING_EAST, null, false));
    }

    @Test
    public void airPlacementIgnoresLineOfSight() {
        Setup setup = new Setup();
        setup.level.box(-1, 0, 1, 1, 2, 1, Blocks.STONE);
        // air placement into (0, 0, 3) with north face, hit location on its south side
        BlockPos pos = SUPPORT;
        HitArea side = HitArea.of(new AABB(pos), Direction.SOUTH, false);
        ItemUseTarget target = new ItemUseTarget(pos, pos, new HitArea(Direction.NORTH, side.box(), false), null);

        HitAreaAimCalculator.Aim aim = setup.search(target, EYE, LOOKING_EAST, null, true);

        assertNotNull(aim);
        assertEquals(4, aim.hit().getLocation().z, 1e-6);
        assertEquals(pos, aim.hit().getBlockPos());
    }

    @Test
    public void findsPartOfFaceSatisfyingRequirement() {
        Setup setup = new Setup();
        Vec3 eye = new Vec3(-2, 1.62, 0.5);
        RotationRequirement requirement = new RotationRequirement.Horizontal(Direction.EAST);
        ItemUseTarget target = supportTarget(requirement, HitHeight.ANY);
        // looking at the face center is on the boundary between south and east
        assertFalse(requirement.isSatisfied(RotationUtils.getRotation(eye, target.area().center())));

        HitAreaAimCalculator.Aim aim = setup.search(target, eye, LOOKING_EAST, null, true);

        assertNotNull(aim);
        assertTrue(requirement.isSatisfied(aim.rotation()));
        assertTrue(aim.hit().getLocation().x > 0.5);
        assertOnTarget(target, eye, aim);
    }

    @Test
    public void impossibleWhenNoPartOfFaceSatisfiesRequirement() {
        Setup setup = new Setup();
        // face is too far to look at it steep enough
        ItemUseTarget target = supportTarget(new RotationRequirement.Looking(Direction.DOWN), HitHeight.ANY);

        assertNull(setup.search(target, EYE, LOOKING_EAST, null, false));
    }

    @Test
    public void respectsHitHeight() {
        Setup setup = new Setup();
        ItemUseTarget upper = supportTarget(null, HitHeight.UPPER);
        ItemUseTarget lower = supportTarget(null, HitHeight.LOWER);

        HitAreaAimCalculator.Aim upperAim = setup.search(upper, EYE, LOOKING_EAST, null, true);
        HitAreaAimCalculator.Aim lowerAim = setup.search(lower, EYE, LOOKING_EAST, null, true);

        assertNotNull(upperAim);
        assertNotNull(lowerAim);
        assertTrue(upperAim.hit().getLocation().y > 0.5);
        assertTrue(lowerAim.hit().getLocation().y < 0.5);
    }

    @Test
    public void respectsLimits() {
        Setup setup = new Setup();
        ItemUseTarget target = supportTarget(null, HitHeight.ANY);
        RotationLimits limits = new RotationLimits(30, 30);
        Rotation north = new Rotation(0, 180);
        Rotation south = new Rotation(0, 0);

        assertNull(setup.search(target, EYE, north, limits, true));
        HitAreaAimCalculator.Aim aim = setup.search(target, EYE, south, limits, true);
        assertNotNull(aim);
        assertTrue(Math.abs(aim.rotation().xRot()) <= 30);
    }

    @Test
    public void hitHeightArea() {
        HitArea side = HitArea.of(new AABB(SUPPORT), Direction.NORTH, true);
        HitArea upper = Objects.requireNonNull(side.withHeight(HitHeight.UPPER, 0));
        HitArea lower = Objects.requireNonNull(side.withHeight(HitHeight.LOWER, 0));
        assertEquals(new AABB(0, 0.5, 3, 1, 1, 3), upper.box());
        assertEquals(new AABB(0, 0, 3, 1, 0.5, 3), lower.box());

        // top half of bottom slab side doesn't exist
        HitArea slab = HitArea.of(new AABB(SUPPORT).setMaxY(0.5), Direction.NORTH, true);
        assertNull(slab.withHeight(HitHeight.UPPER, 0));

        // vertical faces don't have halves
        HitArea top = HitArea.of(new AABB(SUPPORT), Direction.UP, true);
        assertSame(top, top.withHeight(HitHeight.UPPER, 1));
    }

    private static ItemUseTarget supportTarget(@Nullable RotationRequirement requirement, HitHeight height) {
        HitArea area = HitArea.of(new AABB(SUPPORT), Direction.NORTH, true).withHeight(height, POS.getY());
        return new ItemUseTarget(POS, SUPPORT, Objects.requireNonNull(area), requirement);
    }

    private static void assertOnTarget(ItemUseTarget target, Vec3 eye, HitAreaAimCalculator.Aim aim) {
        assertEquals(target.clicked(), aim.hit().getBlockPos());
        assertEquals(target.area().face(), aim.hit().getDirection());
        assertTrue(target.area().contains(aim.hit().getLocation()));
        assertEquals(target.area().box().minZ, aim.hit().getLocation().z, 1e-6);
        // hit location is where rotation ray crosses the face
        Vec3 clip = target.area().clip(eye, DeltaRotationCalculator.viewVector(aim.rotation()));
        assertNotNull(clip);
        assertTrue(clip.distanceTo(aim.hit().getLocation()) < 1e-4);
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

        HitAreaAimCalculator.Aim search(ItemUseTarget target, Vec3 eye, Rotation from, @Nullable RotationLimits limits, boolean lineOfSight) {
            // client rotation is the same as from, limits are relative to it
            return new HitAreaAimCalculator(level, limits, lineOfSight).search(player, eye, target, from, from);
        }
    }
}