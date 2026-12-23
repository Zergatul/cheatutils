package com.zergatul.cheatutils.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.BlockEspConfig;
import com.zergatul.cheatutils.configs.modules.BlockEspEntry;
import com.zergatul.cheatutils.configs.modules.PhantomServerConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.block.BlockEsp;
import com.zergatul.cheatutils.modules.esp.block.BlockFinder;
import com.zergatul.cheatutils.modules.esp.block.BlockGroupKey;
import com.zergatul.cheatutils.modules.esp.block.web.ConfigWebApi;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomBlockFinder;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

import java.awt.*;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static com.zergatul.cheatutils.gametest.PhantomServerGameTest.check;
import static com.zergatul.cheatutils.gametest.PhantomServerGameTest.teleport;
import static com.zergatul.cheatutils.gametest.PhantomServerGameTest.waitFor;
import static com.zergatul.cheatutils.gametest.PhantomServerGameTest.waitForWindow;

/**
 * Block ESP entries that use positions from the phantom server.
 * Screenshot "ores" should show cyan boxes of diamond ores under the ground.
 */
public class PhantomBlockEspGameTest implements FabricClientGameTest {

    // Ores near chunk borders depend on the order in which chunks were generated
    private static final double MAX_MISMATCH = 0.02;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<PhantomServerConfig> serverSettings = PhantomServer.INSTANCE.getSettings();
        SettingHandle<BlockEspConfig> espSettings = BlockEsp.INSTANCE.getSettings();
        PhantomServerConfig previousServer = serverSettings.get();
        BlockEspConfig previousEsp = espSettings.get();

        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed(PhantomServerGameTest.SEED);
            s.setGenerateStructures(true);
        }).create()) {
            run(context, diagnostics, world, serverSettings, espSettings);
        } finally {
            context.runOnClient(mc -> {
                serverSettings.set(previousServer);
                espSettings.set(previousEsp);
            });
        }
    }

    private void run(
            ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world,
            SettingHandle<PhantomServerConfig> serverSettings, SettingHandle<BlockEspConfig> espSettings
    ) {
        world.getServer().runCommand("gamemode spectator @p");
        teleport(context, world, Level.OVERWORLD, 0, 0);

        BlockEspEntry entry = BlockEspEntry.defaults()
                .withEnabled(true)
                .withBlocks(ImmutableList.from(Blocks.DEEPSLATE_DIAMOND_ORE))
                .withDrawTracers(false)
                .withDrawBoundingBox(true)
                .withBoundingBoxColor(Color.CYAN);

        diagnostics.step("source can be changed from the web page", () -> context.runOnClient(mc -> {
            espSettings.set(BlockEspConfig.defaults().withEntries(ImmutableList.from(entry)));
            check(getSource(espSettings) == BlockEspEntry.Source.LEVEL, "wrong default");

            ConfigWebApi api = new ConfigWebApi();
            String key = new BlockGroupKey(entry.blocks()).toString();
            try {
                JsonObject json = JsonParser.parseString(api.get()).getAsJsonArray().get(0).getAsJsonObject();
                check(json.get("source").getAsString().equals("LEVEL"), "wrong source in json");
                json.addProperty("source", "PHANTOM_SERVER");
                api.put(key, json.toString());
                check(getSource(espSettings) == BlockEspEntry.Source.PHANTOM_SERVER, "source was not changed");

                // configs saved by the previous versions don't have this property
                json.remove("source");
                api.put(key, json.toString());
                check(getSource(espSettings) == BlockEspEntry.Source.LEVEL, "wrong source when it is missing");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }));

        diagnostics.step("nothing to show without the server", () -> {
            context.runOnClient(mc -> espSettings.update(c -> c.withEntries(ImmutableList.from(entry.withSource(BlockEspEntry.Source.PHANTOM_SERVER)))));
            context.waitFor(mc -> BlockFinder.INSTANCE.getPositions(Blocks.DEEPSLATE_DIAMOND_ORE) == null, 100);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE) == null, "positions without server");
        });

        diagnostics.step("ores are the same as in the real world", () -> {
            context.runOnClient(mc -> serverSettings.set(PhantomServerConfig.defaults()
                    .withEnabled(true).withSeed(PhantomServerGameTest.SEED).withShowStructures(false)));
            waitForWindow(context);
            compare(context, diagnostics, world, Level.OVERWORLD, Blocks.DEEPSLATE_DIAMOND_ORE);
            diagnostics.screenshot("ores");
        });

        diagnostics.step("new block is searched in the loaded chunks", () -> {
            context.runOnClient(mc -> espSettings.update(c -> c.withEntries(c.entries().replaceFirst(
                    e -> true, e -> e.withBlocks(e.blocks().add(Blocks.IRON_ORE).add(Blocks.ANCIENT_DEBRIS))))));
            waitForScan(context, Blocks.IRON_ORE);
            compare(context, diagnostics, world, Level.OVERWORLD, Blocks.IRON_ORE);
            compare(context, diagnostics, world, Level.OVERWORLD, Blocks.DEEPSLATE_DIAMOND_ORE);
        });

        Set<BlockPos> diamonds = getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE);
        BlockPos diamond = diamonds.stream().min((p1, p2) -> Double.compare(p1.distSqr(BlockPos.ZERO), p2.distSqr(BlockPos.ZERO))).orElseThrow();

        diagnostics.step("mined ore is still there", () -> {
            world.getServer().runCommand(String.format(Locale.ROOT, "setblock %d %d %d air", diamond.getX(), diamond.getY(), diamond.getZ()));
            context.waitFor(mc -> mc.level.getBlockState(diamond).isAir(), 100);
            context.waitTicks(5);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE).equals(diamonds), "positions changed");
        });

        diagnostics.step("black list works until rescan", () -> {
            context.runOnClient(mc -> BlockEsp.INSTANCE.addBlackList(diamond));
            check(!getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE).contains(diamond), "position was not removed");
            rescan(context);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE).size() == diamonds.size() - 1, "black list is ignored by rescan");
            context.runOnClient(mc -> BlockEsp.INSTANCE.clearBlackList());
            rescan(context);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE).equals(diamonds), "position was not restored");
        });

        diagnostics.step("positions follow the player", () -> {
            for (int i = 1; i <= 3; i++) {
                teleport(context, world, Level.OVERWORLD, i * 48, 0);
                waitForWindow(context);
                checkInsideClientChunks(context, Blocks.DEEPSLATE_DIAMOND_ORE);
            }
            compare(context, diagnostics, world, Level.OVERWORLD, Blocks.DEEPSLATE_DIAMOND_ORE);
        });

        diagnostics.step("another dimension has its own positions", () -> {
            teleport(context, world, Level.NETHER, 0, 0);
            waitForWindow(context);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE).isEmpty(), "diamonds in the nether");
            compare(context, diagnostics, world, Level.NETHER, Blocks.ANCIENT_DEBRIS);
        });

        diagnostics.step("same positions after return", () -> {
            teleport(context, world, Level.OVERWORLD, 0, 0);
            waitForWindow(context);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE).equals(diamonds), "positions are different");
        });

        diagnostics.step("source can be changed back", () -> {
            context.runOnClient(mc -> espSettings.update(c -> c.withEntries(c.entries().replaceFirst(e -> true, e -> e.withSource(BlockEspEntry.Source.LEVEL)))));
            waitFor(context, mc -> PhantomBlockFinder.INSTANCE.getPositions(Blocks.DEEPSLATE_DIAMOND_ORE) == null);
            context.waitFor(mc -> {
                Set<BlockPos> positions = BlockFinder.INSTANCE.getPositions(Blocks.DEEPSLATE_DIAMOND_ORE);
                return positions != null && !positions.isEmpty();
            }, 200);
            check(!context.computeOnClient(mc -> BlockFinder.INSTANCE.getPositions(Blocks.DEEPSLATE_DIAMOND_ORE).contains(diamond)), "mined diamond in the current world");
        });

        diagnostics.step("nothing to show when the server is disabled", () -> {
            context.runOnClient(mc -> espSettings.update(c -> c.withEntries(c.entries().replaceFirst(e -> true, e -> e.withSource(BlockEspEntry.Source.PHANTOM_SERVER)))));
            waitForScan(context, Blocks.DEEPSLATE_DIAMOND_ORE);
            context.runOnClient(mc -> serverSettings.update(c -> c.withEnabled(false)));
            waitFor(context, mc -> PhantomServer.INSTANCE.getServer() == null);
            check(getPhantom(context, Blocks.DEEPSLATE_DIAMOND_ORE) == null, "positions without server");
            check(context.computeOnClient(mc -> PhantomBlockFinder.INSTANCE.getTotalCount()) == 0, "positions stay in memory");
        });
    }

    private static BlockEspEntry.Source getSource(SettingHandle<BlockEspConfig> settings) {
        return settings.get().entries().stream().findFirst().orElseThrow().source();
    }

    private static Set<BlockPos> getPhantom(ClientGameTestContext context, Block block) {
        return context.computeOnClient(mc -> {
            Set<BlockPos> positions = PhantomBlockFinder.INSTANCE.getPositions(block);
            return positions == null ? null : Set.copyOf(positions);
        });
    }

    private static void rescan(ClientGameTestContext context) {
        Set<BlockPos> before = context.computeOnClient(mc -> PhantomBlockFinder.INSTANCE.getPositions(Blocks.DEEPSLATE_DIAMOND_ORE));
        context.runOnClient(mc -> BlockEsp.INSTANCE.rescan());
        waitFor(context, mc -> {
            Set<BlockPos> positions = PhantomBlockFinder.INSTANCE.getPositions(Blocks.DEEPSLATE_DIAMOND_ORE);
            return positions != null && positions != before;
        });
        waitForScan(context, Blocks.DEEPSLATE_DIAMOND_ORE);
    }

    /** Positions appear chunk by chunk, so wait until their number stops changing. */
    private static void waitForScan(ClientGameTestContext context, Block block) {
        int[] state = { -1, 0 };
        waitFor(context, mc -> {
            Set<BlockPos> positions = PhantomBlockFinder.INSTANCE.getPositions(block);
            int size = positions == null ? 0 : positions.size();
            state[1] = size > 0 && size == state[0] ? state[1] + 1 : 0;
            state[0] = size;
            return state[1] >= 20;
        });
    }

    private static void checkInsideClientChunks(ClientGameTestContext context, Block block) {
        Set<ChunkPos> chunks = new HashSet<>(context.computeOnClient(PhantomServerGameTest::getClientChunks));
        check(getPhantom(context, block).stream().allMatch(pos -> chunks.contains(ChunkPos.containing(pos))), "positions in unloaded chunks");
    }

    private static void compare(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, ResourceKey<Level> dimension, Block block) {
        Set<ChunkPos> chunks = new HashSet<>(context.computeOnClient(PhantomServerGameTest::getClientChunks));
        // The last row of chunks is displayed only if it had all neighbors before, otherwise it can miss ores from them.
        Set<ChunkPos> complete = chunks.stream().filter(chunk -> ChunkPos.rangeClosed(chunk, 1).allMatch(chunks::contains)).collect(Collectors.toSet());
        Set<BlockPos> expected = world.getServer().computeOnServer(server -> {
            ServerLevel level = server.getLevel(dimension);
            Set<BlockPos> positions = new HashSet<>();
            for (ChunkPos pos : chunks) {
                LevelChunk chunk = level.getChunk(pos.x(), pos.z());
                BlockPos.betweenClosed(pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(), pos.getMaxBlockX(), level.getMaxY(), pos.getMaxBlockZ()).forEach(p -> {
                    if (chunk.getBlockState(p).is(block)) {
                        positions.add(p.immutable());
                    }
                });
            }
            return positions;
        });
        Set<BlockPos> actual = getPhantom(context, block);
        long missing = expected.stream().filter(pos -> complete.contains(ChunkPos.containing(pos)) && !actual.contains(pos)).count();
        long extra = actual.stream().filter(pos -> !expected.contains(pos)).count();
        diagnostics.record(block.getName().getString(), String.format(Locale.ROOT, "chunks=%d complete=%d real=%d phantom=%d missing=%d extra=%d",
                chunks.size(), complete.size(), expected.size(), actual.size(), missing, extra));
        check(!actual.isEmpty(), "no blocks to compare");
        check(missing <= actual.size() * MAX_MISMATCH && extra <= actual.size() * MAX_MISMATCH, "too many differences");
    }
}