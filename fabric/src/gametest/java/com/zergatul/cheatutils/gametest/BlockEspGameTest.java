package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.BlockEspConfig;
import com.zergatul.cheatutils.configs.BlocksConfig;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.block.BlockFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import java.util.Locale;
import java.util.Set;

/**
 * Block ESP finds blocks on a worker thread. Chunk copies are scheduled at the end of each frame
 * with a time budget, so every path that fills {@link BlockFinder#blocks} is asynchronous:
 * adding a config, block updates, re-applying all configs, a manual rescan, and chunk unload and load.
 */
public class BlockEspGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        BlocksConfig blocksConfig = context.computeOnClient(mc -> ConfigStore.instance.getConfig().blocks);
        ImmutableList<BlockEspConfig> previous = context.computeOnClient(mc -> blocksConfig.getBlockConfigs());

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            run(context, diagnostics, world, blocksConfig);
        } finally {
            context.runOnClient(mc -> {
                blocksConfig.updateBlockConfigs(previous);
                blocksConfig.apply();
            });
        }
    }

    private void run(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, BlocksConfig blocksConfig) {
        BlockPos feet = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).blockPosition());
        BlockPos[] diamonds = {
                feet.offset(3, 0, 0),
                feet.offset(-2, 1, 4),
                // below the surface
                feet.offset(0, -3, -3)
        };
        BlockPos gold = feet.offset(4, 0, 4);
        for (BlockPos pos : diamonds) {
            setBlock(world, pos, "diamond_block");
        }
        setBlock(world, gold, "gold_block");
        world.getConnection().waitForClientboundPackets();

        BlockEspConfig diamondConfig = BlockEspConfig.createDefault(ImmutableList.from(Blocks.DIAMOND_BLOCK));
        diamondConfig.enabled = true;
        BlockEspConfig goldConfig = BlockEspConfig.createDefault(ImmutableList.from(Blocks.GOLD_BLOCK));
        goldConfig.enabled = true;

        diagnostics.step("adding a config scans loaded chunks", () -> {
            context.runOnClient(mc -> {
                blocksConfig.updateBlockConfigs(new ImmutableList<>());
                blocksConfig.apply();
            });
            context.runOnClient(mc -> blocksConfig.add(diamondConfig));
            long start = System.nanoTime();
            waitForExactly(context, diamondConfig, diamonds);
            diagnostics.record("first-scan-ms", (System.nanoTime() - start) / 1_000_000);
        });

        diagnostics.step("second config scans only its blocks", () -> {
            context.runOnClient(mc -> blocksConfig.add(goldConfig));
            waitForExactly(context, goldConfig, gold);
            waitForExactly(context, diamondConfig, diamonds);
        });

        BlockPos placed = feet.offset(-3, 0, -1);
        diagnostics.step("placed block is found", () -> {
            setBlock(world, placed, "diamond_block");
            waitForExactly(context, diamondConfig, diamonds[0], diamonds[1], diamonds[2], placed);
        });

        diagnostics.step("removed block is dropped", () -> {
            setBlock(world, placed, "air");
            waitForExactly(context, diamondConfig, diamonds);
        });

        // positions that only a full rescan removes
        BlockPos staleDiamond = feet.offset(7, 0, 7);
        BlockPos staleGold = feet.offset(-7, 0, 7);

        diagnostics.step("apply rescans every config", () -> {
            Set<BlockPos> oldSet = context.computeOnClient(mc -> BlockFinder.instance.blocks.get(diamondConfig));
            context.runOnClient(mc -> {
                oldSet.add(staleDiamond);
                BlockFinder.instance.blocks.get(goldConfig).add(staleGold);
                blocksConfig.apply();
            });
            waitForExactly(context, diamondConfig, diamonds);
            waitForExactly(context, goldConfig, gold);
            check(context.computeOnClient(mc -> BlockFinder.instance.blocks.get(diamondConfig) != oldSet), "positions set was not replaced");
        });

        diagnostics.step("rescan finds blocks again", () -> {
            context.runOnClient(mc -> {
                BlockFinder.instance.blocks.get(diamondConfig).add(staleDiamond);
                BlockFinder.instance.blocks.get(goldConfig).add(staleGold);
                BlockFinder.instance.rescan();
            });
            waitForExactly(context, diamondConfig, diamonds);
            waitForExactly(context, goldConfig, gold);
        });

        diagnostics.step("chunk unload drops blocks and chunk load finds them again", () -> {
            world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d %d %d", feet.getX() + 2000, feet.getY(), feet.getZ()));
            waitForExactly(context, diamondConfig);
            waitForExactly(context, goldConfig);

            world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d.5 %d %d.5", feet.getX(), feet.getY(), feet.getZ()));
            world.getClientWorld().waitForChunksRender();
            waitForExactly(context, diamondConfig, diamonds);
            waitForExactly(context, goldConfig, gold);
        });

        BlockPos otherGold = gold.above();
        diagnostics.step("removing a config forgets its blocks", () -> {
            context.runOnClient(mc -> blocksConfig.remove(goldConfig));
            context.waitFor(mc -> !BlockFinder.instance.blocks.containsKey(goldConfig), 100);
            setBlock(world, otherGold, "gold_block");
            setBlock(world, placed, "diamond_block");
            waitForExactly(context, diamondConfig, diamonds[0], diamonds[1], diamonds[2], placed);
            check(!BlockFinder.instance.blocks.containsKey(goldConfig), "gold config is back");
        });

        diagnostics.step("adding a config again respects the blacklist", () -> {
            context.runOnClient(mc -> BlockFinder.instance.addBlackList(gold));
            try {
                context.runOnClient(mc -> blocksConfig.add(goldConfig));
                // The scan visits the blacklisted block first in the same column.
                context.waitFor(mc -> {
                    Set<BlockPos> found = BlockFinder.instance.blocks.get(goldConfig);
                    return found != null && found.contains(otherGold);
                }, 200);
                check(!BlockFinder.instance.blocks.get(goldConfig).contains(gold), "blacklisted gold is back");
            } finally {
                context.runOnClient(mc -> BlockFinder.instance.blackList.remove(gold));
            }
        });
    }

    private static void waitForExactly(ClientGameTestContext context, BlockEspConfig config, BlockPos... expected) {
        Set<BlockPos> expectedSet = Set.of(expected);
        // Unloading the original chunks after a long teleport can take more than 200 ticks.
        int timeout = expected.length == 0 ? 400 : 200;
        context.waitFor(mc -> {
            Set<BlockPos> found = BlockFinder.instance.blocks.get(config);
            return found != null && found.equals(expectedSet);
        }, timeout);
    }

    private static void setBlock(TestSingleplayerContext world, BlockPos pos, String block) {
        world.getServer().runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:%s", pos.getX(), pos.getY(), pos.getZ(), block));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
