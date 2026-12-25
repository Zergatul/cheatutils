package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoBucketConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AutoBucket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/**
 * Auto Bucket uses an item only if it reduces fall damage better than the block player is going to land on, and prefers
 * items which negate the damage completely.
 */
public class AutoBucketGameTest implements ClientGameTest {

    private static final int FALL_HEIGHT = 20;
    private static final int HEIGHTS = 8; // different positions relative to the block at the last ticks of the fall
    private static final int STACK = 16;

    private enum Damage { NONE, REDUCED }

    /**
     * @param landing  block under the center of the player
     * @param neighbor other blocks around it
     * @param offset   player offset from the block center, east
     * @param items    hotbar
     * @param used     the only item which should be used, exactly once, or null
     */
    private record Scenario(String name, Block landing, Block neighbor, double offset, List<Item> items, Item used, Damage damage) {}

    private static final List<Scenario> SCENARIOS = List.of(
            new Scenario("hay is good enough without better item", Blocks.HAY_BLOCK, Blocks.HAY_BLOCK, 0,
                    List.of(Items.HAY_BLOCK, Items.HONEY_BLOCK), null, Damage.REDUCED),
            new Scenario("honey is good enough without better item", Blocks.HONEY_BLOCK, Blocks.HONEY_BLOCK, 0,
                    List.of(Items.HAY_BLOCK, Items.HONEY_BLOCK), null, Damage.REDUCED),
            new Scenario("water is better than hay", Blocks.HAY_BLOCK, Blocks.HAY_BLOCK, 0,
                    List.of(Items.HAY_BLOCK, Items.WATER_BUCKET), Items.WATER_BUCKET, Damage.NONE),
            new Scenario("slime is better than honey", Blocks.HONEY_BLOCK, Blocks.HONEY_BLOCK, 0,
                    List.of(Items.HAY_BLOCK, Items.SLIME_BLOCK), Items.SLIME_BLOCK, Damage.NONE),
            new Scenario("cobweb is better than honey item", Blocks.STONE, Blocks.STONE, 0,
                    List.of(Items.HONEY_BLOCK, Items.COBWEB), Items.COBWEB, Damage.NONE),
            new Scenario("hay is better than stone", Blocks.STONE, Blocks.STONE, 0,
                    List.of(Items.HAY_BLOCK), Items.HAY_BLOCK, Damage.REDUCED),
            new Scenario("placed hay is enough between 2 blocks", Blocks.STONE, Blocks.STONE, 0.4,
                    List.of(Items.HAY_BLOCK), Items.HAY_BLOCK, Damage.REDUCED),
            new Scenario("only one item is used", Blocks.STONE, Blocks.STONE, 0,
                    List.of(Items.WATER_BUCKET, Items.POWDER_SNOW_BUCKET, Items.SLIME_BLOCK, Items.COBWEB), Items.WATER_BUCKET, Damage.NONE),
            new Scenario("no item is needed on slime", Blocks.SLIME_BLOCK, Blocks.SLIME_BLOCK, 0,
                    List.of(Items.HAY_BLOCK, Items.WATER_BUCKET), null, Damage.NONE),
            new Scenario("stone next to hay is dangerous", Blocks.HAY_BLOCK, Blocks.STONE, 0.4,
                    List.of(Items.WATER_BUCKET), Items.WATER_BUCKET, Damage.NONE));

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<AutoBucketConfig> settings = AutoBucket.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        settings.set(AutoBucketConfig.defaults()
                .withEnabled(true)
                .withUseWaterBucket(true)
                .withUsePowderSnowBucket(true)
                .withUseSlimeBlock(true)
                .withUseHoneyBlock(true)
                .withUseCobweb(true)
                .withUseHayBale(true));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            // 1.21.1: player can't be damaged for the first 60 ticks
            world.getServer().waitFor(server -> connection.getServerPlayer().tickCount > 60);
            BlockPos start = context.computeOnClient(mc -> mc.player.blockPosition().below());
            StringBuilder errors = new StringBuilder();
            for (int i = 0; i < SCENARIOS.size(); i++) {
                Scenario scenario = SCENARIOS.get(i);
                // far enough for water from other scenarios
                BlockPos ground = start.offset((i % 4 - 1) * 24, 0, (i / 4 - 1) * 24);
                diagnostics.step(scenario.name, () -> {
                    for (int j = 0; j < HEIGHTS; j++) {
                        double height = FALL_HEIGHT - j * 0.17;
                        String error = run(context, world, connection, scenario, ground, height);
                        if (error != null) {
                            errors.append('\n').append(scenario.name).append(", height ").append(height).append(": ").append(error);
                        }
                    }
                });
            }
            if (!errors.isEmpty()) {
                throw new AssertionError(errors.toString());
            }
        }
    }

    private static String run(ClientGameTestContext context, TestSingleplayerContext world, TestServerConnection connection, Scenario scenario, BlockPos ground, double height) {
        world.getServer().runOnServer(server -> {
            for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-9, 1, -9), ground.offset(9, 3, 9))) {
                connection.getServerLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-2, 0, -2), ground.offset(2, 0, 2))) {
                Block block = pos.equals(ground) ? scenario.landing : scenario.neighbor;
                connection.getServerLevel().setBlockAndUpdate(pos, block.defaultBlockState());
            }
            ServerPlayer player = connection.getServerPlayer();
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(10); // no regeneration
            player.getInventory().clearContent();
            for (int i = 0; i < scenario.items.size(); i++) {
                Item item = scenario.items.get(i);
                player.getInventory().setItem(i, new ItemStack(item, Math.min(STACK, item.getDefaultMaxStackSize())));
            }
            player.connection.teleport(ground.getX() + 0.5 + scenario.offset, ground.getY() + 1 + height, ground.getZ() + 0.5, 0, 0);
        });
        connection.waitForClientboundPackets();
        context.waitFor(mc -> mc.player.getY() > ground.getY() + FALL_HEIGHT / 2.0);
        world.getServer().waitFor(server -> connection.getServerPlayer().getY() < ground.getY() + 3);
        context.waitTicks(10);
        connection.waitForServerboundPackets();

        return world.getServer().computeOnServer(server -> {
            ServerPlayer player = connection.getServerPlayer();
            for (Item item : scenario.items) {
                int count = player.getInventory().countItem(item);
                int expected = Math.min(STACK, item.getDefaultMaxStackSize()) - (item == scenario.used ? 1 : 0);
                if (count != expected) {
                    return "expected " + expected + " of " + item + ", but found " + count;
                }
            }
            float damage = player.getMaxHealth() - player.getHealth();
            boolean valid = switch (scenario.damage) {
                case NONE -> damage == 0;
                case REDUCED -> 0 < damage && damage <= FALL_HEIGHT * 0.2;
            };
            return valid ? null : "expected damage " + scenario.damage + ", but received " + damage;
        });
    }
}
