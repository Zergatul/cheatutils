package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientTestEnvironment;
import com.zergatul.cheatutils.clienttest.ClientTicks;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import com.zergatul.cheatutils.modules.hacks.CrystalAura;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;

public class CrystalAuraTests {

    private static final int FLOOR_Y = -64;
    private static final int WARMUP_TICKS = 20;
    private static final int MEASURED_TICKS = 100;

    @BeforeAll
    public static void init() {
        ClientTestEnvironment.minecraft();
    }

    @AfterEach
    public void cleanup() {
        CrystalAura.INSTANCE.getSettings().set(CrystalAuraConfig.defaults());
        // module drops calculators which keep level and player, same as when leaving the world
        Events.ClientPlayerLoggingOut.trigger();
        ClientTicks.afterPlayerPositionActions().clear();
    }

    @Test
    public void placesSupportThenCrystalOnIt() {
        ClientWorld world = createSlimeScenario();
        enableCrystalAura();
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
     * Same tick repeated: module finds no crystal position, calculates damage of support positions and checks line of
     * sight. Support placement is dropped after each tick, so world doesn't change.
     */
    @Test
    public void benchmarkSupportPlacement() {
        ClientWorld world = createSlimeScenario();
        enableCrystalAura();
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
     * Crying obsidian floor at the bottom of the world, crystals can't be placed without support. Player in netherite
     * armor with Protection IV stands in the middle facing north, dirt in front protects legs. A few big slimes were
     * just killed around the player: medium slimes they split into, and a lot of small slimes from medium ones which
     * were killed too. Blocks hanging in the air make some lines of sight blocked.
     */
    private static ClientWorld createSlimeScenario() {
        ClientWorld world = ClientWorld.create(1);
        world.fill(-16, FLOOR_Y, -16, 16, FLOOR_Y, 16, Blocks.CRYING_OBSIDIAN);

        LocalPlayer player = world.player();
        player.snapTo(0.5, FLOOR_Y + 1, 0.5);
        world.setBlock(0, FLOOR_Y + 1, -1, Blocks.DIRT);

        world.setBlock(2, FLOOR_Y + 3, -2, Blocks.STONE);
        world.setBlock(-2, FLOOR_Y + 2, 1, Blocks.COBBLESTONE);
        world.setBlock(1, FLOOR_Y + 4, 2, Blocks.OAK_PLANKS);

        addKilledBigSlime(world, 0.5, -3);
        addKilledBigSlime(world, 4, 1.5);
        addKilledBigSlime(world, -2.5, 3.5);

        Holder<Enchantment> protection = world.level().registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.PROTECTION);
        world.equip(player, EquipmentSlot.HEAD, enchanted(Items.NETHERITE_HELMET, protection));
        world.equip(player, EquipmentSlot.CHEST, enchanted(Items.NETHERITE_CHESTPLATE, protection));
        world.equip(player, EquipmentSlot.LEGS, enchanted(Items.NETHERITE_LEGGINGS, protection));
        world.equip(player, EquipmentSlot.FEET, enchanted(Items.NETHERITE_BOOTS, protection));

        player.getInventory().setItem(0, new ItemStack(Items.END_CRYSTAL, 64));
        player.getInventory().setItem(1, new ItemStack(Items.OBSIDIAN, 64));

        return world;
    }

    private static void enableCrystalAura() {
        InteractionConfig interaction = InteractionConfig.defaults()
                .withAimMode(AimMode.INSTANT)
                .withRangeMode(RangeMode.STATIC)
                .withStaticRange(4.5)
                .withRequiresLineOfSight(true)
                .withLimitAngleFromCrosshair(false);
        CrystalAura.INSTANCE.getSettings().set(CrystalAuraConfig.defaults()
                .withEnabled(true)
                .withTargets(ImmutableList.from(EntityTypes.SLIME))
                .withAutoPlaceSupport(true)
                .withPlace(interaction)
                .withAttack(interaction));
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
        return EntityTypes.SLIME.getDimensions().width() * size;
    }

    private static void addSlime(ClientWorld world, int size, double x, double z) {
        Slime slime = new Slime(EntityTypes.SLIME, world.level());
        slime.setSize(size, true);
        slime.snapTo(x, FLOOR_Y + 1, z);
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