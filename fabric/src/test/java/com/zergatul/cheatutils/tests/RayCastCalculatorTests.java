package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.DeltaRotationCalculator;
import com.zergatul.cheatutils.calculators.RayCastCalculator;
import com.zergatul.cheatutils.calculators.RayCastCalculator.BlockEntry;
import com.zergatul.cheatutils.calculators.RayCastCalculator.EntityEntry;
import com.zergatul.cheatutils.calculators.RayCastCalculator.Entry;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class RayCastCalculatorTests {

    private static final Vec3 SOURCE = new Vec3(0.5, 0.5, 0.5);
    private static final Rotation SOUTH = new Rotation(0, 0);
    private static final Rotation NORTH = new Rotation(0, 180);
    private static final Rotation EAST = new Rotation(0, -90);
    private static final Rotation DOWN = new Rotation(90, 0);

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void ordersEntitiesAndBlocksByHitLocation() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        MockPlayer far = addPlayer(level, 0.5, 10.5);
        MockPlayer near = addPlayer(level, 0.5, 2.5);
        level.block(0, 0, 1, Blocks.STONE);
        level.block(0, 0, 4, Blocks.STONE);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, SOUTH, 12).iterator();

        assertBlock(hits.next(), 1, 1);
        assertEntity(hits.next(), near);
        assertBlock(hits.next(), 4, 4);
        assertEntity(hits.next(), far);
        assertFalse(hits.hasNext());
        assertThrows(NoSuchElementException.class, hits::next);
    }

    @Test
    public void usesOutlineShapesAndSkipsMissesAndOutOfRangeHits() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        addPlayer(level, 1.1, 2.5);
        addPlayer(level, 0.5, 6.5);
        level.block(0, 0, 1, Blocks.WATER);
        level.block(0, 0, 2, Blocks.STONE_SLAB);
        level.block(0, 0, 3, Blocks.COBWEB);
        level.block(0, 0, 6, Blocks.STONE);

        Iterator<Entry> hits = new RayCastCalculator(level)
                .calculate(exclude, new Vec3(0.5, 0.5625, 0.5), SOUTH, 5)
                .iterator();

        assertBlock(hits.next(), 3, 3);
        assertFalse(hits.hasNext());
    }

    @Test
    public void checksLaterBlocksOnlyWhenIterationContinues() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        addPlayer(level, 0.5, 10.5);
        level.block(0, 0, 1, Blocks.STONE);

        Iterable<Entry> result = new RayCastCalculator(level).calculate(exclude, SOURCE, SOUTH, 10);
        Iterator<Entry> hits = result.iterator();
        assertTrue(hits.hasNext());
        assertTrue(hits.hasNext());
        assertBlock(hits.next(), 1, 1);

        level.block(0, 0, 8, Blocks.STONE);
        assertBlock(hits.next(), 8, 8);
        assertBlock(result.iterator().next(), 1, 1);
    }

    @Test
    public void reportsSourceForContainingHitboxAndTraversesNegativeDirection() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        MockPlayer containing = addPlayer(level, 0.5, 0.5);
        level.block(0, 0, -2, Blocks.STONE);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, NORTH, 5).iterator();

        EntityEntry first = assertInstanceOf(EntityEntry.class, hits.next());
        assertSame(containing, first.getEntity());
        assertEquals(SOURCE, first.getLocation());
        BlockEntry block = assertBlock(hits.next(), -2, -1);
        assertEquals(Direction.SOUTH, block.getDirection());
        assertFalse(hits.hasNext());
    }

    @Test
    public void skipsContainingHitboxThatCannotBePickedFromInside() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        MockPlayer containing = new MockPlayer(level, "Inside") {
            @Override
            public boolean canBePickedFromInside() {
                return false;
            }
        };
        containing.setPos(0.5, 0, 0.5);
        level.addFreshEntity(containing);
        MockPlayer target = addPlayer(level, 0.5, 3.5);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, SOUTH, 5).iterator();

        assertEntity(hits.next(), target);
        assertFalse(hits.hasNext());
    }

    @Test
    public void ordersByIntersectionEvenWhenEntityBoundsAreCloser() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 3.5);
        target.setBoundingBox(new AABB(-3, 0, 2.4, 4, 1, 6));
        level.block(2, 0, 2, Blocks.STONE);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, new Rotation(0, -45), 10).iterator();

        assertEquals(new BlockPos(2, 0, 2), assertInstanceOf(BlockEntry.class, hits.next()).getBlockPos());
        assertEntity(hits.next(), target);
        assertFalse(hits.hasNext());
    }

    @Test
    public void ordersBlockBeforeEntityAtSameDistance() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        MockPlayer target = addPlayer(level, 0.5, 3.5);
        // entity bounds are closer to the source than the hit, so entity is clipped before the block cell is checked
        target.setBoundingBox(new AABB(-5, 0, 2, 5, 1, 4));
        level.block(0, 0, 2, Blocks.STONE);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, new Rotation(0, -10), 5).iterator();

        BlockEntry block = assertInstanceOf(BlockEntry.class, hits.next());
        EntityEntry entity = assertInstanceOf(EntityEntry.class, hits.next());
        assertFalse(hits.hasNext());
        assertEquals(new BlockPos(0, 0, 2), block.getBlockPos());
        assertSame(target, entity.getEntity());
        assertEquals(block.getLocation(), entity.getLocation());
    }

    @Test
    public void skipsEntitiesRidingSameVehicle() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        MockPlayer mount = addPlayer(level, 0.5, 1.5);
        MockPlayer passenger = addPlayer(level, 0.5, 2.5);
        MockPlayer target = addPlayer(level, 0.5, 4.5);
        assertTrue(exclude.startRiding(mount, true, false));
        assertTrue(passenger.startRiding(mount, true, false));

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, SOUTH, 6).iterator();

        assertEntity(hits.next(), target);
        assertFalse(hits.hasNext());

        EntityHitResult vanilla = ProjectileUtil.getEntityHitResult(
                exclude, SOURCE, SOURCE.add(0, 0, 6), new AABB(SOURCE, SOURCE.add(0, 0, 6)).inflate(1),
                EntitySelector.CAN_BE_PICKED, Double.MAX_VALUE);
        assertNotNull(vanilla);
        assertSame(target, vanilla.getEntity());
    }

    @Test
    public void skipsBlockBehindOriginFace() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        level.block(0, 0, 0, Blocks.STONE);
        level.block(0, 0, -1, Blocks.STONE);
        Vec3 source = new Vec3(0.5, 0.5, 0);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, source, NORTH, 5).iterator();

        BlockEntry block = assertInstanceOf(BlockEntry.class, hits.next());
        assertFalse(hits.hasNext());
        assertEquals(new BlockPos(0, 0, -1), block.getBlockPos());
        assertTrue(block.isInside());
        assertEquals(Direction.SOUTH, block.getDirection());
        // VoxelShape.clip reports point slightly after the source when ray starts inside the shape
        assertEquals(-0.005, block.getLocation().z, 1e-6);
        assertSameHit(vanillaClip(level, exclude, source, NORTH, 5), block.getHitResult());
    }

    @Test
    public void reportsInsideHitWhenSourceIsInBlock() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        level.block(0, 0, 0, Blocks.STONE);
        level.block(0, 0, 2, Blocks.STONE);

        Iterator<Entry> hits = new RayCastCalculator(level).calculate(exclude, SOURCE, SOUTH, 5).iterator();

        BlockEntry inside = assertBlock(hits.next(), 0, 0.505);
        assertTrue(inside.isInside());
        assertEquals(Direction.NORTH, inside.getDirection());
        BlockEntry next = assertBlock(hits.next(), 2, 2);
        assertFalse(next.isInside());
        assertFalse(hits.hasNext());
    }

    @Test
    public void reportsHitFace() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        level.block(2, 0, 0, Blocks.STONE);
        level.block(0, -2, 0, Blocks.STONE);
        level.block(0, 0, 2, Blocks.STONE);
        level.block(0, 0, -2, Blocks.STONE);
        RayCastCalculator calculator = new RayCastCalculator(level);

        assertEquals(Direction.WEST, firstBlock(calculator.calculate(exclude, SOURCE, EAST, 5)).getDirection());
        assertEquals(Direction.UP, firstBlock(calculator.calculate(exclude, SOURCE, DOWN, 5)).getDirection());
        assertEquals(Direction.NORTH, firstBlock(calculator.calculate(exclude, SOURCE, SOUTH, 5)).getDirection());
        assertEquals(Direction.SOUTH, firstBlock(calculator.calculate(exclude, SOURCE, NORTH, 5)).getDirection());
    }

    @Test
    public void usesInteractionShapeForHitFace() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        level.block(0, 0, 0, Blocks.CAULDRON);
        Vec3 source = new Vec3(0.5, 1.2, 0.5);
        Rotation rotation = new Rotation(45, 0);

        BlockEntry block = firstBlock(new RayCastCalculator(level).calculate(exclude, source, rotation, 2));

        // ray hits inner wall of the cauldron, but face comes from interaction shape top
        assertEquals(14.0 / 16, block.getLocation().z, 1e-8);
        assertEquals(Direction.UP, block.getDirection());
        assertSameHit(vanillaClip(level, exclude, source, rotation, 2), block.getHitResult());
    }

    @Test
    public void reportsSlabSurfaceInsideItsVoxel() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        level.block(0, 0, 0, Blocks.STONE_SLAB);

        Iterator<Entry> hits = new RayCastCalculator(level)
                .calculate(exclude, new Vec3(0.5, 2, 0.5), DOWN, 4)
                .iterator();

        BlockEntry hit = assertInstanceOf(BlockEntry.class, hits.next());
        assertEquals(BlockPos.ZERO, hit.getBlockPos());
        assertEquals(0.5, hit.getLocation().y, 1e-8);
        assertEquals(Direction.UP, hit.getDirection());
        assertFalse(hits.hasNext());
    }

    @Test
    public void keepsOrderWhenOutlineSticksOutOfItsCell() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, -3);
        level.block(0, 0, 0, Blocks.SHULKER_BOX);
        ShulkerBoxBlockEntity shulker = assertInstanceOf(ShulkerBoxBlockEntity.class, level.getBlockEntity(BlockPos.ZERO));
        BlockState state = level.getBlockState(BlockPos.ZERO);
        shulker.triggerEvent(1, 1);
        for (int i = 0; i < 10; i++) {
            ShulkerBoxBlockEntity.tick(level, BlockPos.ZERO, state, shulker);
        }
        assertEquals(1.5, state.getShape(level, BlockPos.ZERO).max(Direction.Axis.Y), 1e-8);

        // entity sits inside the lid, ray goes through lid -> entity -> shulker cell
        MockPlayer target = addPlayer(level, 0.5, 0.5);
        target.setBoundingBox(new AABB(0.4, 1.0, 0.15, 0.6, 1.3, 0.25));
        Vec3 source = new Vec3(0.5, 1.4, -1);
        Rotation rotation = new Rotation((float) Math.toDegrees(Math.atan(0.3)), 0);

        List<Entry> hits = toList(new RayCastCalculator(level).calculate(exclude, source, rotation, 3));

        assertEquals(2, hits.size());
        assertEntity(hits.get(0), target);
        BlockEntry block = assertInstanceOf(BlockEntry.class, hits.get(1));
        assertEquals(BlockPos.ZERO, block.getBlockPos());
        assertEquals(Direction.UP, block.getDirection());
        assertEquals(1, block.getLocation().y, 1e-8);
        assertEquals(1.0 / 3, block.getLocation().z, 1e-3);

        // vanilla reports the lid, which is the documented difference
        BlockHitResult vanilla = vanillaClip(level, exclude, source, rotation, 3);
        assertEquals(Direction.NORTH, vanilla.getDirection());
        assertEquals(0, vanilla.getLocation().z, 1e-8);
    }

    @Test
    public void returnsNothingForInvalidRange() {
        MockLevel level = MockLevel.create();
        MockPlayer exclude = addPlayer(level, 0.5, 0.5);
        level.block(0, 0, 1, Blocks.STONE);
        RayCastCalculator calculator = new RayCastCalculator(level);

        assertFalse(calculator.calculate(exclude, SOURCE, SOUTH, 0).iterator().hasNext());
        assertFalse(calculator.calculate(exclude, SOURCE, SOUTH, -1).iterator().hasNext());
        assertFalse(calculator.calculate(exclude, SOURCE, SOUTH, Double.NaN).iterator().hasNext());
        assertFalse(calculator.calculate(exclude, SOURCE, SOUTH, Double.POSITIVE_INFINITY).iterator().hasNext());
    }

    @Test
    public void matchesVanillaOnRandomScenes() {
        Block[] blocks = {
                Blocks.STONE, Blocks.STONE_SLAB, Blocks.OAK_STAIRS, Blocks.COBWEB, Blocks.GLASS_PANE,
                Blocks.CAULDRON, Blocks.LANTERN, Blocks.END_ROD, Blocks.WATER, Blocks.OAK_FENCE
        };
        int size = 8;
        Random random = new Random(12345);
        int blockHits = 0, entityHits = 0, pickedEntities = 0;

        for (int scene = 0; scene < 20; scene++) {
            MockLevel level = MockLevel.create();
            for (int x = 0; x < size; x++) {
                for (int y = 0; y < size; y++) {
                    for (int z = 0; z < size; z++) {
                        if (random.nextDouble() < 0.15) {
                            level.block(x, y, z, blocks[random.nextInt(blocks.length)]);
                        }
                    }
                }
            }

            List<MockPlayer> entities = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                MockPlayer entity = addPlayer(level, 0, 0);
                double x = random.nextDouble() * size, y = random.nextDouble() * size, z = random.nextDouble() * size;
                entity.setBoundingBox(new AABB(x, y, z,
                        x + 0.1 + random.nextDouble() * 1.5,
                        y + 0.1 + random.nextDouble() * 1.5,
                        z + 0.1 + random.nextDouble() * 1.5));
                entities.add(entity);
            }

            MockPlayer exclude = addPlayer(level, 0, 0);
            RayCastCalculator calculator = new RayCastCalculator(level);

            for (int ray = 0; ray < 150; ray++) {
                exclude.snapTo(
                        1 + random.nextDouble() * (size - 2),
                        1 + random.nextDouble() * (size - 2) - exclude.getEyeHeight(),
                        1 + random.nextDouble() * (size - 2),
                        random.nextFloat() * 360 - 180,
                        random.nextFloat() * 180 - 90);
                // LivingEntity.getViewYRot uses head rotation
                exclude.setYHeadRot(exclude.getYRot());
                Vec3 source = exclude.getEyePosition();
                Rotation rotation = new Rotation(exclude.getXRot(), exclude.getYRot());
                double range = 1 + random.nextDouble() * 7;
                Vec3 end = source.add(exclude.getViewVector(1).scale(range));
                String context = "scene=" + scene + " ray=" + ray;

                List<Entry> hits = toList(calculator.calculate(exclude, source, rotation, range));

                // ordered by distance, blocks before entities on ties
                for (int i = 1; i < hits.size(); i++) {
                    double previous = source.distanceToSqr(hits.get(i - 1).getLocation());
                    double current = source.distanceToSqr(hits.get(i).getLocation());
                    assertTrue(previous <= current, context);
                    if (previous == current) {
                        assertFalse(hits.get(i - 1) instanceof EntityEntry && hits.get(i) instanceof BlockEntry, context);
                    }
                }

                // every block outline hit, same as BlockGetter.clipWithInteractionOverride for each cell
                Map<BlockPos, BlockHitResult> expectedBlocks = new HashMap<>();
                ClipContext clipContext = new ClipContext(source, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, exclude);
                for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, size - 1, size - 1, size - 1)) {
                    BlockState state = level.getBlockState(pos);
                    VoxelShape shape = clipContext.getBlockShape(state, level, pos);
                    BlockHitResult hit = level.clipWithInteractionOverride(source, end, pos.immutable(), shape, state);
                    if (hit != null) {
                        expectedBlocks.put(pos.immutable(), hit);
                    }
                }
                Map<BlockPos, BlockHitResult> actualBlocks = new HashMap<>();
                for (Entry entry : hits) {
                    if (entry instanceof BlockEntry block) {
                        assertNull(actualBlocks.put(block.getBlockPos(), block.getHitResult()), context);
                    }
                }
                assertEquals(expectedBlocks.keySet(), actualBlocks.keySet(), context);
                expectedBlocks.forEach((pos, hit) -> assertSameHit(hit, actualBlocks.get(pos)));
                blockHits += actualBlocks.size();

                // every entity hit, same rules as ProjectileUtil.getEntityHitResult
                Map<Entity, Vec3> expectedEntities = new IdentityHashMap<>();
                boolean sourceInsideEntity = false;
                for (MockPlayer entity : entities) {
                    AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
                    Optional<Vec3> clip = box.clip(source, end);
                    if (box.contains(source)) {
                        sourceInsideEntity = true;
                        expectedEntities.put(entity, clip.orElse(source));
                    } else {
                        clip.ifPresent(location -> expectedEntities.put(entity, location));
                    }
                }
                Map<Entity, Vec3> actualEntities = new IdentityHashMap<>();
                for (Entry entry : hits) {
                    if (entry instanceof EntityEntry entity) {
                        assertNull(actualEntities.put(entity.getEntity(), entity.getLocation()), context);
                    }
                }
                assertEquals(expectedEntities.size(), actualEntities.size(), context);
                expectedEntities.forEach((entity, location) -> assertEquals(location, actualEntities.get(entity), context));
                entityHits += actualEntities.size();

                // first block is what Entity.pick returns
                BlockHitResult vanillaBlock = vanillaClip(level, exclude, source, rotation, range);
                Optional<BlockEntry> firstBlock = hits.stream().filter(e -> e instanceof BlockEntry).map(e -> (BlockEntry) e).findFirst();
                if (vanillaBlock.getType() == HitResult.Type.MISS) {
                    assertTrue(firstBlock.isEmpty(), context);
                } else {
                    assertSameHit(vanillaBlock, firstBlock.orElseThrow().getHitResult());
                }

                // first entry is what LocalPlayer.pick returns
                // vanilla can replace entity containing the source with another one, so skip such rays
                if (sourceInsideEntity) {
                    continue;
                }
                HitResult vanilla = vanillaPick(exclude, range);
                if (vanilla instanceof EntityHitResult vanillaEntity) {
                    EntityEntry first = assertInstanceOf(EntityEntry.class, hits.getFirst(), context);
                    assertSame(vanillaEntity.getEntity(), first.getEntity(), context);
                    assertTrue(vanillaEntity.getLocation().distanceTo(first.getLocation()) < 1e-9, context);
                    pickedEntities++;
                } else if (vanilla.getType() == HitResult.Type.BLOCK) {
                    BlockEntry first = assertInstanceOf(BlockEntry.class, hits.getFirst(), context);
                    assertSameHit((BlockHitResult) vanilla, first.getHitResult());
                } else {
                    assertTrue(hits.isEmpty(), context);
                }
            }
        }

        // make sure random scenes actually cover something
        assertTrue(blockHits > 500, "block hits: " + blockHits);
        assertTrue(entityHits > 100, "entity hits: " + entityHits);
        assertTrue(pickedEntities > 50, "picked entities: " + pickedEntities);
    }

    /** Copy of LocalPlayer.pick without range filtering (filterHitResult) */
    private static HitResult vanillaPick(Entity cameraEntity, double range) {
        double maxDistance = range;
        double maxDistanceSq = Mth.square(maxDistance);
        Vec3 from = cameraEntity.getEyePosition(1);
        HitResult blockHitResult = cameraEntity.pick(maxDistance, 1, false);
        double blockDistanceSq = blockHitResult.getLocation().distanceToSqr(from);
        if (blockHitResult.getType() != HitResult.Type.MISS) {
            maxDistanceSq = blockDistanceSq;
            maxDistance = Math.sqrt(maxDistanceSq);
        }

        Vec3 direction = cameraEntity.getViewVector(1);
        Vec3 to = from.add(direction.x * maxDistance, direction.y * maxDistance, direction.z * maxDistance);
        AABB box = cameraEntity.getBoundingBox().expandTowards(direction.scale(maxDistance)).inflate(1.0, 1.0, 1.0);
        EntityHitResult entityHitResult = ProjectileUtil.getEntityHitResult(cameraEntity, from, to, box, EntitySelector.CAN_BE_PICKED, maxDistanceSq);
        return entityHitResult != null && entityHitResult.getLocation().distanceToSqr(from) < blockDistanceSq ? entityHitResult : blockHitResult;
    }

    /** Same as Entity.pick */
    private static BlockHitResult vanillaClip(MockLevel level, Entity exclude, Vec3 source, Rotation rotation, double range) {
        Vec3 end = source.add(DeltaRotationCalculator.viewVector(rotation).scale(range));
        return level.clip(new ClipContext(source, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, exclude));
    }

    private static List<Entry> toList(Iterable<Entry> entries) {
        List<Entry> list = new ArrayList<>();
        entries.forEach(list::add);
        return list;
    }

    private static BlockEntry firstBlock(Iterable<Entry> entries) {
        return assertInstanceOf(BlockEntry.class, entries.iterator().next());
    }

    private static MockPlayer addPlayer(MockLevel level, double x, double z) {
        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(x, 0, z);
        level.addFreshEntity(player);
        return player;
    }

    private static BlockEntry assertBlock(Entry entry, int blockZ, double hitZ) {
        BlockEntry block = assertInstanceOf(BlockEntry.class, entry);
        assertEquals(new BlockPos(0, 0, blockZ), block.getBlockPos());
        assertEquals(hitZ, block.getLocation().z, 1e-8);
        return block;
    }

    private static void assertEntity(Entry entry, MockPlayer expected) {
        EntityEntry entity = assertInstanceOf(EntityEntry.class, entry);
        assertSame(expected, entity.getEntity());
        assertEquals(expected.getBoundingBox().minZ - expected.getPickRadius(), entity.getLocation().z, 1e-8);
    }

    private static void assertSameHit(BlockHitResult expected, BlockHitResult actual) {
        assertEquals(expected.getType(), actual.getType());
        assertEquals(expected.getBlockPos(), actual.getBlockPos());
        assertEquals(expected.getLocation(), actual.getLocation());
        assertEquals(expected.getDirection(), actual.getDirection());
        assertEquals(expected.isInside(), actual.isInside());
    }
}