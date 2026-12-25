package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.FullBrightConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.framework.TestWorldBuilder;
import com.zergatul.cheatutils.gametest.framework.TestWorldSave;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Other tests rely on these guarantees: exact ticks and frames, packets delivered within the tick, worlds only in memory. */
public class FrameworkGameTest implements ClientGameTest {

    /** Accessed on the client thread */
    private List<Frame> frames;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            diagnostics.step("client and server run the same number of ticks", () -> checkTicks(context, world));
            diagnostics.step("wait stops at the tick limit", () -> checkWaitLimit(context, world));
            diagnostics.step("frames divide the tick", () -> checkFrames(context, world, diagnostics));
            diagnostics.step("client receives packets in the next tick", () -> checkClientboundPackets(context, world));
            diagnostics.step("server receives movement in the same tick", () -> checkMovement(context, world));
        }

        TestWorldSave save;
        BlockPos pos;
        TestWorldBuilder builder = context.worldBuilder()
                .preset(WorldPresets.NORMAL)
                .seed(5)
                .generateStructures()
                .gameMode(GameType.CREATIVE); // the player suffocates in the Nether
        try (TestSingleplayerContext world = builder.create()) {
            world.getConnection().waitForChunksRender();
            diagnostics.screenshot("overworld");
            save = world.getWorldSave();
            pos = world.getServer().computeOnServer(server -> {
                ServerPlayer player = world.getConnection().getServerPlayer();
                BlockPos block = player.blockPosition().above(5);
                player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
                player.level().setBlockAndUpdate(block, Blocks.GOLD_BLOCK.defaultBlockState());
                return block;
            });
            diagnostics.step("world is not on the disk", () -> checkStorage(context, world));
            diagnostics.step("change dimension", () -> {
                world.getServer().runCommand("execute in minecraft:the_nether run tp @p 0 80 0");
                context.waitFor(mc -> mc.level.dimension() == Level.NETHER && mc.screen == null);
                world.getConnection().waitForChunksRender();
                world.getServer().runCommand("execute in minecraft:overworld run tp @p %d %d %d".formatted(pos.getX(), pos.getY() + 1, pos.getZ()));
                context.waitFor(mc -> mc.level.dimension() == Level.OVERWORLD && mc.screen == null);
            });
        }

        try (TestSingleplayerContext world = save.open()) {
            diagnostics.step("inventory and blocks are restored", () -> {
                context.waitFor(mc -> mc.player.getInventory().getItem(3).is(Items.DIAMOND));
                context.waitFor(mc -> mc.level.getBlockState(pos).is(Blocks.GOLD_BLOCK));
                checkStorage(context, world);
            });
        }

        // the runner should clean this up, see FrameworkIsolationGameTest
        context.setFramesPerTick(4);
        context.getInput().holdKey(options -> options.keyUp);
        context.runOnClient(mc -> mc.options.fov().set(100));
        SettingHandle<FullBrightConfig> settings = FullBright.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        settings.set(FullBrightConfig.defaults().withEnabled(true));
    }

    private static void checkTicks(ClientGameTestContext context, TestSingleplayerContext world) {
        assertTicks(context, world, 200, () -> context.waitTicks(200));
        assertTicks(context, world, 1, () -> context.getInput().pressKey(options -> options.keyHotbarSlots[0]));
        assertTicks(context, world, 1, () -> world.getConnection().waitForServerboundPackets());
        assertTicks(context, world, 1, () -> world.getConnection().waitForClientboundPackets());

        // the server must not tick on its own
        assertTicks(context, world, 0, () -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static void checkWaitLimit(ClientGameTestContext context, TestSingleplayerContext world) {
        int[] checks = new int[1];
        assertTicks(context, world, 5, () -> assertEquals("waited ticks", 5, context.waitFor(mc -> checks[0]++ == 5, 5)));
        assertTicks(context, world, 5, () -> assertFails(() -> context.waitFor(mc -> false, 5)));
        assertTicks(context, world, 5, () -> assertFails(() -> world.getServer().waitFor(server -> false, 5)));
    }

    private void checkFrames(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics) {
        context.runOnClient(mc -> {
            Events.AfterRenderWorld.add(event -> {
                if (frames != null) {
                    frames.add(new Frame(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), mc.getDeltaTracker().getGameTimeDeltaTicks()));
                }
            });
        });

        assertFrames(context, List.of(new Frame(1, 1)), context::waitTick);
        context.setFramesPerTick(4);
        assertTicks(context, world, 1, () -> assertFrames(context,
                List.of(new Frame(0.25f, 0.25f), new Frame(0.5f, 0.25f), new Frame(0.75f, 0.25f), new Frame(1, 0.25f)),
                context::waitTick));
        context.setFramesPerTick(1);
        assertTicks(context, world, 0, () -> assertFrames(context, List.of(new Frame(1, 0)), () -> diagnostics.screenshot("frames")));
    }

    private static void checkClientboundPackets(ClientGameTestContext context, TestSingleplayerContext world) {
        BlockPos pos = context.computeOnClient(mc -> mc.player.blockPosition().above(3));
        setBlock(world, pos, Blocks.GOLD_BLOCK);
        context.waitTick();
        assertBlock(context, pos, Blocks.AIR);
        context.waitTick();
        assertBlock(context, pos, Blocks.GOLD_BLOCK);

        setBlock(world, pos, Blocks.AIR);
        world.getConnection().waitForClientboundPackets();
        assertBlock(context, pos, Blocks.AIR);
    }

    private static void checkMovement(ClientGameTestContext context, TestSingleplayerContext world) {
        Vec3 start = context.computeOnClient(mc -> mc.player.position());
        for (int i = 0; i < 20; i++) {
            context.getInput().holdKeyFor(options -> options.keyUp, 1);
            Vec3 client = context.computeOnClient(mc -> mc.player.position());
            Vec3 server = world.getServer().computeOnServer(s -> world.getConnection().getServerPlayer().position());
            if (client.distanceTo(server) > 1e-3) {
                throw new AssertionError("Tick " + i + ": client is at " + client + ", server is at " + server);
            }
        }
        if (context.computeOnClient(mc -> mc.player.position()).distanceTo(start) < 2) {
            throw new AssertionError("Player did not move");
        }
    }

    private static void checkStorage(ClientGameTestContext context, TestSingleplayerContext world) {
        Path root = world.getServer().computeOnServer(server -> server.getWorldPath(LevelResource.ROOT));
        if (root.getFileSystem() == FileSystems.getDefault()) {
            throw new AssertionError("World is saved to " + root.toAbsolutePath());
        }

        // Minecraft creates this directory at startup, it must stay empty
        Path saves = context.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("saves"));
        if (Files.exists(saves)) {
            try (Stream<Path> files = Files.list(saves)) {
                assertEquals("files in " + saves, 0, files.count());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static void setBlock(TestSingleplayerContext world, BlockPos pos, Block block) {
        world.getServer().runOnServer(server -> world.getConnection().getServerLevel().setBlockAndUpdate(pos, block.defaultBlockState()));
    }

    private static void assertBlock(ClientGameTestContext context, BlockPos pos, Block expected) {
        Block actual = context.computeOnClient(mc -> mc.level.getBlockState(pos).getBlock());
        if (actual != expected) {
            throw new AssertionError("Client block: expected " + expected + ", got " + actual);
        }
    }

    private static void assertTicks(ClientGameTestContext context, TestSingleplayerContext world, int ticks, Runnable action) {
        int client = context.computeOnClient(mc -> mc.player.tickCount);
        int server = world.getServer().computeOnServer(MinecraftServer::getTickCount);
        long time = Util.getMillis();
        action.run();
        assertEquals("client ticks", ticks, context.computeOnClient(mc -> mc.player.tickCount) - client);
        assertEquals("server ticks", ticks, world.getServer().computeOnServer(MinecraftServer::getTickCount) - server);
        assertEquals("milliseconds", ticks * 50L, Util.getMillis() - time);
    }

    /** Some versions need several frames to take a screenshot, so repeated frames are ignored. */
    private void assertFrames(ClientGameTestContext context, List<Frame> expected, Runnable action) {
        context.runOnClient(mc -> frames = new ArrayList<>());
        action.run();
        List<Frame> actual = context.computeOnClient(mc -> frames.stream().distinct().toList());
        context.runOnClient(mc -> frames = null);
        if (!actual.equals(expected)) {
            throw new AssertionError("Expected frames " + expected + ", got " + actual);
        }
    }

    private static void assertFails(Runnable action) {
        try {
            action.run();
        } catch (AssertionError e) {
            return;
        }
        throw new AssertionError("Wait did not fail");
    }

    private static void assertEquals(String name, long expected, long actual) {
        if (actual != expected) {
            throw new AssertionError(name + ": expected " + expected + ", got " + actual);
        }
    }

    private record Frame(float partialTick, float deltaTicks) {}
}
