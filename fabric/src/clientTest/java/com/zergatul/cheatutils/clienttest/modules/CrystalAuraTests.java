package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientSession;
import com.zergatul.cheatutils.clienttest.ClientTicks;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.clienttest.mixins.ServerboundInteractPacketAccessor;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import com.zergatul.cheatutils.modules.hacks.CrystalAura;
import com.zergatul.cheatutils.utils.CrystalAuraDamageCalculator;
import com.zergatul.cheatutils.utils.FastCrystalAuraDamageCalculator;
import com.zergatul.cheatutils.utils.VanillaCrystalAuraDamageCalculator;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;

public class CrystalAuraTests {

    private static final int GROUND_Y = ClientWorld.DEFAULT_Y - 1;
    private static final int FLOOR_Y = -64;
    private static final int WARMUP_TICKS = 20;
    private static final int MEASURED_TICKS = 100;

    @AutoClose
    private final ClientSession session = new ClientSession();

    @AfterEach
    public void cleanup() {
        CrystalAura.INSTANCE.getSettings().set(CrystalAuraConfig.defaults());
        ClientTicks.afterPlayerPositionActions().clear();
    }

    /** Obsidian under the target is the closest, but crystal can't be placed into the target. */
    @Test
    public void placesCrystalNextToTarget() {
        ClientWorld world = createArena();
        world.addPlayer("Target", 3.5, ClientWorld.DEFAULT_Y, 0.5);
        world.setBlock(3, GROUND_Y, 0, Blocks.OBSIDIAN);
        world.setBlock(2, GROUND_Y, 0, Blocks.OBSIDIAN);
        world.setBlock(2, GROUND_Y, 2, Blocks.OBSIDIAN);
        world.setBlock(1, GROUND_Y, -2, Blocks.OBSIDIAN);
        world.setBlock(-2, GROUND_Y, 0, Blocks.OBSIDIAN);
        enable(rankingConfig());

        assertEquals(new BlockPos(2, GROUND_Y, 0), placeCrystal(world));
        assertTrue(world.player().getMainHandItem().is(Items.END_CRYSTAL));
    }

    /** Wall covers the target from the closer position, explosion there deals only minimal damage. */
    @Test
    public void prefersExposedPositionOverCloserCoveredOne() {
        ClientWorld world = createArena();
        world.addPlayer("Target", 3.5, ClientWorld.DEFAULT_Y, 0.5);
        world.fill(2, GROUND_Y + 1, 0, 2, GROUND_Y + 2, 0, Blocks.STONE);
        // 2 blocks from the target, behind the wall
        world.setBlock(1, GROUND_Y, 0, Blocks.OBSIDIAN);
        // 3 blocks from the target
        world.setBlock(3, GROUND_Y, 3, Blocks.OBSIDIAN);
        enable(rankingConfig());

        assertEquals(new BlockPos(3, GROUND_Y, 3), placeCrystal(world));
    }

    /**
     * Without armor, position 4 blocks from the armored target deals more damage than position 6 blocks from the
     * unarmored one. Netherite armor without enchantments makes the second position better.
     */
    @Test
    public void armorReducesTargetDamage() {
        ClientWorld world = createArmorScenario();
        RemotePlayer armored = world.addPlayer("Armored", 8.5, ClientWorld.DEFAULT_Y, 0.5);
        world.addPlayer("Unarmored", -7.5, ClientWorld.DEFAULT_Y, 0.5);
        equipNetherite(world, armored, null);
        enable(rankingConfig());

        assertEquals(new BlockPos(-2, GROUND_Y, 0), placeCrystal(world));
    }

    /** Same as {@link #armorReducesTargetDamage()}, both wear netherite armor, but only one has Blast Protection. */
    @Test
    public void blastProtectionReducesTargetDamage() {
        ClientWorld world = createArmorScenario();
        RemotePlayer enchanted = world.addPlayer("Enchanted", 8.5, ClientWorld.DEFAULT_Y, 0.5);
        RemotePlayer plain = world.addPlayer("Plain", -7.5, ClientWorld.DEFAULT_Y, 0.5);
        equipNetherite(world, enchanted, Enchantments.BLAST_PROTECTION);
        equipNetherite(world, plain, null);
        enable(rankingConfig());

        assertEquals(new BlockPos(-2, GROUND_Y, 0), placeCrystal(world));
    }

    /** Damage calculator reads armor once per calculation, the next calculation sees new armor. */
    @Test
    public void damageCalculatorReadsArmorInEveryCalculation() {
        ClientWorld world = createArena();
        RemotePlayer target = world.addPlayer("Target", 3.5, ClientWorld.DEFAULT_Y, 0.5);
        Vec3 crystal = new Vec3(1.5, ClientWorld.DEFAULT_Y, 0.5);
        Vec3 eyePos = world.player().getEyePosition();
        CrystalAuraDamageCalculator calculator = new FastCrystalAuraDamageCalculator();

        calculator.begin(world.level(), defaultConfig(), eyePos, 4.5);
        float unarmored = calculator.calculateEndCrystalDamage(crystal, target);
        calculator.end();

        equipNetherite(world, target, null);
        calculator.begin(world.level(), defaultConfig(), eyePos, 4.5);
        float armored = calculator.calculateEndCrystalDamage(crystal, target);
        calculator.end();

        CrystalAuraDamageCalculator fresh = new FastCrystalAuraDamageCalculator();
        fresh.begin(world.level(), defaultConfig(), eyePos, 4.5);
        assertEquals(fresh.calculateEndCrystalDamage(crystal, target), armored);
        fresh.end();
        assertTrue(armored < unarmored, armored + " with armor, " + unarmored + " without");
    }

    /**
     * Position closer to the target is in the open, next to the player. The other one is behind a wall, explosion
     * there deals only minimal damage to the player. Line of sight is off, the wall hides that obsidian from the player.
     */
    @Test
    public void skipsPositionWithTooMuchSelfDamage() {
        ClientWorld world = createArena();
        world.addPlayer("Target", 0.5, ClientWorld.DEFAULT_Y, 3.5);
        world.fill(1, GROUND_Y + 1, 2, 3, GROUND_Y + 2, 2, Blocks.STONE);
        // 1 block from the target, 2 blocks from the player
        world.setBlock(0, GROUND_Y, 2, Blocks.OBSIDIAN);
        // 2 blocks from the target, behind the wall
        world.setBlock(2, GROUND_Y, 3, Blocks.OBSIDIAN);
        CrystalAuraConfig config = withLineOfSight(rankingConfig(), false);

        enable(config);
        assertEquals(new BlockPos(0, GROUND_Y, 2), placeCrystal(world));

        enable(config.withMaxSelfDamage(6));
        assertEquals(new BlockPos(2, GROUND_Y, 3), placeCrystal(world));
    }

    /** Each target alone takes less than Min Target Damage, both together take more. */
    @Test
    public void sumsDamageOfAllTargets() {
        ClientWorld world = createArena();
        world.setBlock(0, GROUND_Y, 3, Blocks.OBSIDIAN);
        // 3 blocks from the crystal, takes 56 damage
        world.addPlayer("Target1", -2.5, ClientWorld.DEFAULT_Y, 3.5);
        enable(rankingConfig().withMinTargetDamage(80));

        assertNull(placeCrystal(world));

        world.addPlayer("Target2", 3.5, ClientWorld.DEFAULT_Y, 3.5);
        assertEquals(new BlockPos(0, GROUND_Y, 3), placeCrystal(world));
    }

    /** Crystal next to the target is attacked, and nothing is placed while crystals are broken. */
    @Test
    public void breaksCrystalWithMostDamage() {
        ClientWorld world = createArena();
        world.addPlayer("Target", 4.5, ClientWorld.DEFAULT_Y, 0.5);
        world.setBlock(2, GROUND_Y, 0, Blocks.OBSIDIAN);
        world.setBlock(-2, GROUND_Y, 0, Blocks.OBSIDIAN);
        world.setBlock(3, GROUND_Y, 2, Blocks.OBSIDIAN);
        world.addEndCrystal(-2, GROUND_Y, 0);
        EndCrystal near = world.addEndCrystal(2, GROUND_Y, 0);
        enable(rankingConfig());

        List<Packet<?>> packets = tick(world);
        assertEquals(List.of(near.getId()), attackedEntityIds(packets));
        assertTrue(packets.stream().noneMatch(ServerboundUseItemOnPacket.class::isInstance), "No placement in " + packets);
    }

    @Test
    public void fastBreakSkipsRelogBatch() {
        joinWithFastBreak();
        session.disconnect();

        // Login and both spawns are processed together, before the first tick in the new world.
        Events.BeforeProcessQueuedPackets.trigger();
        ClientWorld world = session.join(1);
        checkFastBreakAfterTransition(world);
    }

    @Test
    public void fastBreakWorksInFirstBatchAfterLogin() {
        joinWithFastBreak();
        session.disconnect();

        Events.BeforeProcessQueuedPackets.trigger();
        ClientWorld world = session.join(1);
        Events.AfterProcessQueuedPackets.trigger();

        Events.BeforeProcessQueuedPackets.trigger();
        world.addPlayer("Target", 3.5, ClientWorld.DEFAULT_Y, 0.5);
        EndCrystal crystal = world.addEndCrystal(2, GROUND_Y, 0);
        Events.AfterProcessQueuedPackets.trigger();
        assertEquals(List.of(crystal.getId()), attackedEntityIds(world.takeSentPackets()));
    }

    @Test
    public void fastBreakSkipsDimensionChangeBatch() {
        joinWithFastBreak();

        Events.BeforeProcessQueuedPackets.trigger();
        ClientWorld world = session.changeDimension(Level.NETHER);
        checkFastBreakAfterTransition(world);
    }

    @Test
    public void fastBreakSkipsRespawnBatchInSameLevel() {
        ClientWorld world = joinWithFastBreak();

        Events.BeforeProcessQueuedPackets.trigger();
        session.respawn();
        checkFastBreakAfterTransition(world);
    }

    @Test
    public void placesSupportThenCrystalOnIt() {
        ClientWorld world = createSlimeScenario();
        enableSlimeScenario();
        world.clearSentPackets();

        // crying obsidian floor, crystal needs support
        ClientTicks.run();
        BlockHitResult supportHit = findUseItemOn(world.takeSentPackets()).getHitResult();
        BlockPos supportPos = supportHit.getBlockPos().relative(supportHit.getDirection());
        assertTrue(world.player().getMainHandItem().is(Items.OBSIDIAN));
        // client predicts placement
        assertEquals(Blocks.OBSIDIAN, world.level().getBlockState(supportPos).getBlock());

        ClientTicks.run();
        BlockHitResult crystalHit = findUseItemOn(world.takeSentPackets()).getHitResult();
        assertEquals(supportPos, crystalHit.getBlockPos());
        assertTrue(world.player().getMainHandItem().is(Items.END_CRYSTAL));
    }

    /**
     * Player and target stand on blocks at build limit, target in the middle of a platform. Support on the platform
     * next to the target would be the best, but blocks can't be placed above build limit, so support goes next to the
     * platform edge facing the player.
     */
    @Test
    public void placesSupportOnlyInsideBuildHeight() {
        ClientWorld world = session.join(1);
        int top = world.level().getMaxBuildHeight() - 1;
        world.setBlock(0, top, 0, Blocks.CRYING_OBSIDIAN);
        world.player().moveTo(0.5, top + 1, 0.5);
        world.fill(3, top, -2, 7, top, 2, Blocks.CRYING_OBSIDIAN);
        world.addPlayer("Target", 5.5, top + 1, 0.5);
        world.player().getInventory().setItem(0, new ItemStack(Items.END_CRYSTAL, 64));
        world.player().getInventory().setItem(1, new ItemStack(Items.OBSIDIAN, 64));
        enable(rankingConfig().withAutoPlaceSupport(true));

        BlockHitResult hit = findUseItemOn(tick(world)).getHitResult();
        assertEquals(new BlockPos(2, top, 0), hit.getBlockPos().relative(hit.getDirection()));
    }

    /**
     * Fast calculator doesn't cast rays from points under the block crystal stands on, vanilla one casts all rays.
     * Crystals on every block and on every support position around the player.
     */
    @Test
    public void fastDamageMatchesVanillaAndBound() {
        ClientWorld world = createSlimeScenario();
        LocalPlayer player = world.player();
        List<LivingEntity> slimes = new ArrayList<>();
        world.level().entitiesForRendering().forEach(entity -> {
            if (entity instanceof Slime slime) {
                slimes.add(slime);
            }
        });
        // target damage is returned as is
        CrystalAuraConfig config = defaultConfig().withMinTargetDamage(0).withMaxSelfDamage(100);
        CrystalAuraDamageCalculator fast = new FastCrystalAuraDamageCalculator();
        CrystalAuraDamageCalculator vanilla = new VanillaCrystalAuraDamageCalculator();
        fast.begin(world.level(), config, player.getEyePosition(), 4.5);
        vanilla.begin(world.level(), config, player.getEyePosition(), 4.5);

        int supports = 0;
        int blocks = 0;
        for (BlockPos pos : BlockPos.betweenClosed(-4, FLOOR_Y, -4, 4, FLOOR_Y + 3, 4)) {
            if (!world.level().getBlockState(pos.above()).isAir()) {
                continue;
            }

            Vec3 crystal = Vec3.atBottomCenterOf(pos.above());
            float expected, actual, bound;
            if (world.level().getBlockState(pos).isAir()) {
                expected = vanilla.calculatePossibleDamage(player, slimes, crystal, pos);
                actual = fast.calculatePossibleDamage(player, slimes, crystal, pos);
                bound = fast.calculateMaxPossibleDamage(slimes, crystal, pos);
                supports++;
            } else {
                expected = vanilla.calculatePossibleDamage(player, slimes, crystal);
                actual = fast.calculatePossibleDamage(player, slimes, crystal);
                bound = fast.calculateMaxPossibleDamage(slimes, crystal);
                assertEquals(vanilla.calculateEndCrystalDamage(crystal, player), fast.calculateEndCrystalDamage(crystal, player), "self " + pos);
                assertTrue(fast.calculateMaxEndCrystalDamage(crystal, player) >= fast.calculateEndCrystalDamage(crystal, player), "self " + pos);
                blocks++;
            }

            assertTrue(expected > 0, "targets " + pos);
            assertEquals(expected, actual, "targets " + pos);
            assertTrue(bound >= actual, "targets " + pos);
        }

        fast.end();
        vanilla.end();
        assertTrue(supports > 100 && blocks > 50, supports + " supports, " + blocks + " blocks");
    }

    /**
     * Same tick repeated: module finds no crystal position, calculates damage of support positions and checks line of
     * sight. Support placement is dropped after each tick, so world doesn't change.
     */
    @Test
    public void benchmarkSupportPlacement() {
        ClientWorld world = createSlimeScenario();
        enableSlimeScenario();
        Queue<Runnable> actions = ClientTicks.afterPlayerPositionActions();

        // class loading and interpreted code; cold only when this test runs alone
        long firstTick = 0;
        long[] times = new long[MEASURED_TICKS];
        for (int i = -WARMUP_TICKS; i < MEASURED_TICKS; i++) {
            ClientTicks.start();
            long start = System.nanoTime();
            ClientTicks.afterPlayerAiStep();
            long time = System.nanoTime() - start;
            assertEquals(1, actions.size(), "support placement is queued");
            actions.clear();
            ClientTicks.end();

            if (i == -WARMUP_TICKS) {
                firstTick = time;
            }
            if (i >= 0) {
                times[i] = time;
            }
        }

        Arrays.sort(times);
        long sum = Arrays.stream(times).sum();
        System.out.printf(
                "CrystalAura.onAfterPlayerAiStep, support placement, %d slimes%n" +
                "  first tick: %.2f ms%n" +
                "  %d ticks after %d warmup: min %.2f ms, median %.2f ms, mean %.2f ms, p90 %.2f ms, max %.2f ms%n",
                countSlimes(world),
                millis(firstTick),
                MEASURED_TICKS, WARMUP_TICKS,
                millis(times[0]),
                millis(times[MEASURED_TICKS / 2]),
                millis(sum / MEASURED_TICKS),
                millis(times[MEASURED_TICKS * 9 / 10]),
                millis(times[MEASURED_TICKS - 1]));
    }

    /**
     * Stone ground, player stands at 0.5,{@value ClientWorld#DEFAULT_Y},0.5 without armor and has only end crystals.
     * Tests put obsidian and targets around.
     */
    private ClientWorld createArena() {
        ClientWorld world = session.join(1);
        world.fill(-12, GROUND_Y, -12, 12, GROUND_Y, 12, Blocks.STONE);
        world.player().getInventory().setItem(0, new ItemStack(Items.END_CRYSTAL, 64));
        return world;
    }

    /**
     * Targets are added at x=8.5 and x=-7.5. Crystal on the east obsidian is 4 blocks from the east target and
     * 12 blocks from the west one. Crystal on the west obsidian is 6 blocks from the west target and 10 blocks from
     * the east one.
     */
    private ClientWorld createArmorScenario() {
        ClientWorld world = createArena();
        world.setBlock(4, GROUND_Y, 0, Blocks.OBSIDIAN);
        world.setBlock(-2, GROUND_Y, 0, Blocks.OBSIDIAN);
        return world;
    }

    /**
     * Crying obsidian floor at the bottom of the world, crystals can't be placed without support. Player in netherite
     * armor with Protection IV stands in the middle facing north, dirt in front protects legs. Pillars and blocks
     * hanging in the air give more support positions at different heights and block some lines of sight.
     * <p>
     * A lot of big slimes were just killed around the player: medium slimes they split into, and a lot of small slimes
     * from medium ones which were killed too. Two big slimes are still alive.
     */
    private ClientWorld createSlimeScenario() {
        ClientWorld world = session.join(1);
        world.fill(-16, FLOOR_Y, -16, 16, FLOOR_Y, 16, Blocks.CRYING_OBSIDIAN);

        LocalPlayer player = world.player();
        player.moveTo(0.5, FLOOR_Y + 1, 0.5);
        world.setBlock(0, FLOOR_Y + 1, -1, Blocks.DIRT);

        // pillars 2 blocks high, x and z
        for (int[] xz : new int[][] { {-3, -2}, {3, -3}, {-1, 3}, {4, -1}, {-4, -4}, {-2, 0}, {3, 4} }) {
            world.fill(xz[0], FLOOR_Y + 1, xz[1], xz[0], FLOOR_Y + 2, xz[1], Blocks.COBBLESTONE);
        }
        // single blocks on the floor, x and z
        for (int[] xz : new int[][] { {-4, 1}, {-3, 1}, {2, 3}, {-2, -4}, {-4, -1} }) {
            world.setBlock(xz[0], FLOOR_Y + 1, xz[1], Blocks.DIRT);
        }
        // blocks hanging in the air, x, height above the floor and z
        for (int[] xyz : new int[][] {
                {-2, 2, 1}, {1, 2, 4}, {-3, 2, -1}, {2, 2, 1}, {4, 2, 3},
                {2, 3, -2}, {-1, 3, -2}, {3, 3, 0}, {-3, 3, 3}, {0, 3, 2}, {-2, 3, -3}, {1, 3, -4}, {-4, 3, 2},
                {1, 4, 2} }) {
            world.setBlock(xyz[0], FLOOR_Y + xyz[1], xyz[2], Blocks.STONE);
        }

        addKilledBigSlime(world, 0.5, -3);
        addKilledBigSlime(world, 4, 1.5);
        addKilledBigSlime(world, -2.5, 3.5);
        addKilledBigSlime(world, 6.5, -5);
        addKilledBigSlime(world, -6.5, -4.5);
        addKilledBigSlime(world, -7, 2);
        addKilledBigSlime(world, 1.5, 7);
        addKilledBigSlime(world, 6.5, 6);
        addSlime(world, 4, -3.5, -7);
        addSlime(world, 4, 8, -0.5);

        Holder<Enchantment> protection = getEnchantment(world, Enchantments.PROTECTION);
        world.equip(player, EquipmentSlot.HEAD, enchanted(Items.NETHERITE_HELMET, protection));
        world.equip(player, EquipmentSlot.CHEST, enchanted(Items.NETHERITE_CHESTPLATE, protection));
        world.equip(player, EquipmentSlot.LEGS, enchanted(Items.NETHERITE_LEGGINGS, protection));
        world.equip(player, EquipmentSlot.FEET, enchanted(Items.NETHERITE_BOOTS, protection));

        player.getInventory().setItem(0, new ItemStack(Items.END_CRYSTAL, 64));
        player.getInventory().setItem(1, new ItemStack(Items.OBSIDIAN, 64));

        return world;
    }

    /** Instant aim with line of sight, static 4.5 reach for both placing and breaking, player targets. */
    private static CrystalAuraConfig defaultConfig() {
        InteractionConfig interaction = InteractionConfig.defaults()
                .withAimMode(AimMode.INSTANT)
                .withRangeMode(RangeMode.STATIC)
                .withStaticRange(4.5)
                .withRequiresLineOfSight(true)
                .withLimitAngleFromCrosshair(false);
        return CrystalAuraConfig.defaults()
                .withEnabled(true)
                .withPlace(interaction)
                .withAttack(interaction);
    }

    /** Position is chosen only by target damage: any damage is enough, self damage is ignored, no support. */
    private static CrystalAuraConfig rankingConfig() {
        return defaultConfig()
                .withMinTargetDamage(1)
                .withMaxSelfDamage(100)
                .withAutoPlaceSupport(false);
    }

    private static CrystalAuraConfig withLineOfSight(CrystalAuraConfig config, boolean value) {
        return config
                .withPlace(config.place().withRequiresLineOfSight(value))
                .withAttack(config.attack().withRequiresLineOfSight(value));
    }

    private static void enableSlimeScenario() {
        enable(defaultConfig()
                .withTargets(ImmutableList.from(EntityType.SLIME))
                .withAutoPlaceSupport(true));
    }

    private static void enable(CrystalAuraConfig config) {
        CrystalAura.INSTANCE.getSettings().set(config);
    }

    private ClientWorld joinWithFastBreak() {
        CrystalAuraConfig config = rankingConfig();
        enable(config.withAutoPlace(false).withAutoBreak(true).withFastBreak(true)
                .withAttack(config.attack().withAimMode(AimMode.NONE)));
        Events.BeforeProcessQueuedPackets.trigger();
        ClientWorld world = session.join(1);
        Events.AfterProcessQueuedPackets.trigger();
        // Prime eye position and reach. At the same coordinates after relog, stale values pass the range check.
        session.tick(1);
        return world;
    }

    /** Finish the batch that replaced the player, then process another spawn without an intervening tick. */
    private static void checkFastBreakAfterTransition(ClientWorld world) {
        world.addPlayer("Target", 3.5, ClientWorld.DEFAULT_Y, 0.5);
        world.addEndCrystal(2, GROUND_Y, 0);
        Events.AfterProcessQueuedPackets.trigger();
        assertEquals(List.of(), attackedEntityIds(world.takeSentPackets()));

        Events.BeforeProcessQueuedPackets.trigger();
        EndCrystal next = world.addEndCrystal(-2, GROUND_Y, 0);
        Events.AfterProcessQueuedPackets.trigger();
        assertEquals(List.of(next.getId()), attackedEntityIds(world.takeSentPackets()));
    }

    private static List<Integer> attackedEntityIds(List<Packet<?>> packets) {
        return packets.stream()
                .filter(ServerboundInteractPacket.class::isInstance)
                .map(packet -> ((ServerboundInteractPacketAccessor) packet).getEntityId_Test())
                .toList();
    }

    private static List<Packet<?>> tick(ClientWorld world) {
        world.clearSentPackets();
        ClientTicks.run();
        return world.takeSentPackets();
    }

    /** Runs a tick, returns block the crystal was placed on, or {@code null} when nothing was placed. */
    private static @Nullable BlockPos placeCrystal(ClientWorld world) {
        List<Packet<?>> packets = tick(world);
        List<ServerboundUseItemOnPacket> uses = packets.stream()
                .filter(ServerboundUseItemOnPacket.class::isInstance)
                .map(ServerboundUseItemOnPacket.class::cast)
                .toList();
        if (uses.isEmpty()) {
            return null;
        }

        assertEquals(1, uses.size(), "Item uses in " + packets);
        assertTrue(world.player().getItemInHand(uses.getFirst().getHand()).is(Items.END_CRYSTAL));
        return uses.getFirst().getHitResult().getBlockPos();
    }

    /**
     * Big slime at x,z split into 4 medium slimes, first one is alive, others were killed and split into 4 small
     * slimes each. Offsets are from {@code AbstractCubeMob.remove}, slimes have already fallen to the floor.
     */
    private static void addKilledBigSlime(ClientWorld world, double x, double z) {
        for (int i = 0; i < 4; i++) {
            double mediumX = x + splitOffsetX(4, i);
            double mediumZ = z + splitOffsetZ(4, i);
            if (i == 0) {
                addSlime(world, 2, mediumX, mediumZ);
                continue;
            }
            for (int j = 0; j < 4; j++) {
                addSlime(world, 1, mediumX + splitOffsetX(2, j), mediumZ + splitOffsetZ(2, j));
            }
        }
    }

    private static double splitOffsetX(int parentSize, int index) {
        return (index % 2 - 0.5) * slimeWidth(parentSize) / 2;
    }

    private static double splitOffsetZ(int parentSize, int index) {
        return (index / 2 - 0.5) * slimeWidth(parentSize) / 2;
    }

    private static double slimeWidth(int size) {
        return EntityType.SLIME.getDimensions().width() * size;
    }

    private static void addSlime(ClientWorld world, int size, double x, double z) {
        Slime slime = new Slime(EntityType.SLIME, world.level());
        slime.setSize(size, true);
        slime.moveTo(x, FLOOR_Y + 1, z);
        world.addEntity(slime);
    }

    private static int countSlimes(ClientWorld world) {
        int count = 0;
        for (var entity : world.level().entitiesForRendering()) {
            if (entity instanceof Slime) {
                count++;
            }
        }
        return count;
    }

    /** Full netherite armor, every piece has level IV of the enchantment when it is not {@code null}. */
    private static void equipNetherite(ClientWorld world, LivingEntity entity, @Nullable ResourceKey<Enchantment> enchantment) {
        Item[] items = { Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS };
        EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
        for (int i = 0; i < items.length; i++) {
            ItemStack stack = enchantment != null ? enchanted(items[i], getEnchantment(world, enchantment)) : new ItemStack(items[i]);
            world.equip(entity, slots[i], stack);
        }
    }

    private static Holder<Enchantment> getEnchantment(ClientWorld world, ResourceKey<Enchantment> key) {
        return world.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static ItemStack enchanted(Item item, Holder<Enchantment> enchantment) {
        ItemStack stack = new ItemStack(item);
        stack.enchant(enchantment, 4);
        return stack;
    }

    private static ServerboundUseItemOnPacket findUseItemOn(List<Packet<?>> packets) {
        return packets.stream()
                .filter(ServerboundUseItemOnPacket.class::isInstance)
                .map(ServerboundUseItemOnPacket.class::cast)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No item use in " + packets));
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }
}