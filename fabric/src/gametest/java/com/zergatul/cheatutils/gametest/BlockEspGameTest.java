package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.BlockEspConfig;
import com.zergatul.cheatutils.configs.modules.BlockEspEntry;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.block.BlockEsp;
import com.zergatul.cheatutils.modules.esp.block.BlockFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Locale;
import java.util.Set;

/**
 * Block ESP finds blocks on a worker thread. Chunk copies are scheduled at the end of each frame
 * with a time budget, so every path that fills the positions is asynchronous:
 * adding blocks to the config, block updates, a manual rescan, and chunk unload and load.
 */
public class BlockEspGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<BlockEspConfig> settings = BlockEsp.INSTANCE.getSettings();
        BlockEspConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            run(context, diagnostics, world, settings);
        } finally {
            context.runOnClient(mc -> settings.set(previous));
        }
    }

    private void run(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, SettingHandle<BlockEspConfig> settings) {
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

        BlockEspEntry diamondEntry = BlockEspEntry.defaults().withEnabled(true).withBlocks(ImmutableList.from(Blocks.DIAMOND_BLOCK));
        BlockEspEntry goldEntry = BlockEspEntry.defaults().withEnabled(true).withBlocks(ImmutableList.from(Blocks.GOLD_BLOCK));

        diagnostics.step("adding an entry scans loaded chunks", () -> {
            context.runOnClient(mc -> settings.set(BlockEspConfig.defaults()));
            context.runOnClient(mc -> settings.update(c -> c.withEntries(c.entries().add(diamondEntry))));
            long start = System.nanoTime();
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds);
            diagnostics.record("first-scan-ms", (System.nanoTime() - start) / 1_000_000);
        });

        diagnostics.step("second entry scans only its blocks", () -> {
            context.runOnClient(mc -> settings.update(c -> c.withEntries(c.entries().add(goldEntry))));
            waitForExactly(context, Blocks.GOLD_BLOCK, gold);
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds);
        });

        BlockPos placed = feet.offset(-3, 0, -1);
        diagnostics.step("placed block is found", () -> {
            setBlock(world, placed, "diamond_block");
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds[0], diamonds[1], diamonds[2], placed);
        });

        diagnostics.step("removed block is dropped", () -> {
            setBlock(world, placed, "air");
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds);
        });

        // positions that only a full rescan removes
        BlockPos staleDiamond = feet.offset(7, 0, 7);
        BlockPos staleGold = feet.offset(-7, 0, 7);

        BlockPos emerald = feet.offset(-4, 0, 2);
        diagnostics.step("changing entry blocks scans only added blocks", () -> {
            setBlock(world, emerald, "emerald_block");
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(mc -> {
                BlockFinder.INSTANCE.getPositons(Blocks.DIAMOND_BLOCK).add(staleDiamond);
                BlockFinder.INSTANCE.getPositons(Blocks.GOLD_BLOCK).add(staleGold);
                settings.update(c -> c.withEntries(c.entries().replaceFirst(
                        e -> e.equals(diamondEntry),
                        e -> e.withBlocks(e.blocks().add(Blocks.EMERALD_BLOCK)))));
            });
            waitForExactly(context, Blocks.EMERALD_BLOCK, emerald);
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds[0], diamonds[1], diamonds[2], staleDiamond);
            waitForExactly(context, Blocks.GOLD_BLOCK, gold, staleGold);
        });

        diagnostics.step("removing a block from an entry keeps the others", () -> {
            context.runOnClient(mc -> settings.update(c -> c.withEntries(c.entries().replaceFirst(
                    e -> e.blocks().contains(Blocks.EMERALD_BLOCK),
                    e -> diamondEntry))));
            context.waitFor(mc -> BlockFinder.INSTANCE.getPositons(Blocks.EMERALD_BLOCK) == null, 100);
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds[0], diamonds[1], diamonds[2], staleDiamond);
        });

        diagnostics.step("rescan finds blocks again", () -> {
            context.runOnClient(mc -> BlockFinder.INSTANCE.rescan());
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds);
            waitForExactly(context, Blocks.GOLD_BLOCK, gold);
        });

        diagnostics.step("chunk unload drops blocks and chunk load finds them again", () -> {
            // ClientChunkCache indexes chunks modulo its width. A distant teleport can leave old chunks
            // in unused slots. Moving by one cache width makes the new chunks replace the original ones.
            int width = context.computeOnClient(mc -> (int) Math.sqrt(BlockEventsProcessor.INSTANCE.getRawChunks().length()));
            world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d %d %d", feet.getX() + width * 16, feet.getY(), feet.getZ()));
            waitForExactly(context, Blocks.DIAMOND_BLOCK);
            waitForExactly(context, Blocks.GOLD_BLOCK);
            // Let the destination finish loading before teleporting back. On 1.21.1 disconnecting
            // during generation can leave the server rescheduling chunk unloads in stopServer.
            world.getClientWorld().waitForChunksRender();

            world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d %d %d", feet.getX(), feet.getY(), feet.getZ()));
            world.getClientWorld().waitForChunksRender();
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds);
            waitForExactly(context, Blocks.GOLD_BLOCK, gold);
        });

        BlockPos otherGold = gold.above();
        diagnostics.step("removing an entry forgets its blocks", () -> {
            context.runOnClient(mc -> settings.update(c -> c.withEntries(c.entries().remove(goldEntry))));
            context.waitFor(mc -> BlockFinder.INSTANCE.getPositons(Blocks.GOLD_BLOCK) == null, 100);
            setBlock(world, otherGold, "gold_block");
            setBlock(world, placed, "diamond_block");
            waitForExactly(context, Blocks.DIAMOND_BLOCK, diamonds[0], diamonds[1], diamonds[2], placed);
            check(BlockFinder.INSTANCE.getPositons(Blocks.GOLD_BLOCK) == null, "gold is tracked again");
        });

        diagnostics.step("adding an entry again respects the blacklist", () -> {
            context.runOnClient(mc -> BlockFinder.INSTANCE.addBlackList(gold));
            try {
                context.runOnClient(mc -> settings.update(c -> c.withEntries(c.entries().add(goldEntry))));
                // The scan visits the blacklisted block first in the same column.
                context.waitFor(mc -> {
                    Set<BlockPos> found = BlockFinder.INSTANCE.getPositons(Blocks.GOLD_BLOCK);
                    return found != null && found.contains(otherGold);
                }, 200);
                check(!BlockFinder.INSTANCE.getPositons(Blocks.GOLD_BLOCK).contains(gold), "blacklisted gold is back");
            } finally {
                context.runOnClient(mc -> BlockFinder.INSTANCE.clearBlackList());
            }
        });
    }

    private static void waitForExactly(ClientGameTestContext context, Block block, BlockPos... expected) {
        Set<BlockPos> expectedSet = Set.of(expected);
        // Unloading the original chunks after a long teleport can take more than 200 ticks.
        int timeout = expected.length == 0 ? 400 : 200;
        context.waitFor(mc -> {
            Set<BlockPos> found = BlockFinder.INSTANCE.getPositons(block);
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
