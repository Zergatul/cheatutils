package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.framework.TestWorldBuilder;
import com.zergatul.cheatutils.gametest.framework.TestWorldSave;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Other tests rely on these guarantees: exact ticks, packets delivered within the tick, worlds only in memory. */
public class FrameworkGameTest implements ClientGameTest {

    private static final int TICKS = 200;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            diagnostics.step("client and server run the same number of ticks", () -> checkTicks(context, world));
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
            pos = world.getServer().computeOnServer(_ -> {
                ServerPlayer player = world.getConnection().getServerPlayer();
                BlockPos block = player.blockPosition().above(5);
                player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
                player.level().setBlockAndUpdate(block, Blocks.GOLD_BLOCK.defaultBlockState());
                return block;
            });
            diagnostics.step("world is not on the disk", () -> checkStorage(context, world));
            diagnostics.step("change dimension", () -> {
                world.getServer().runCommand("execute in minecraft:the_nether run tp @p 0 80 0");
                context.waitFor(mc -> mc.level.dimension() == Level.NETHER && mc.gui.screen() == null);
                world.getConnection().waitForChunksRender();
                world.getServer().runCommand("execute in minecraft:overworld run tp @p %d %d %d".formatted(pos.getX(), pos.getY() + 1, pos.getZ()));
                context.waitFor(mc -> mc.level.dimension() == Level.OVERWORLD && mc.gui.screen() == null);
            });
        }

        try (TestSingleplayerContext world = save.open()) {
            diagnostics.step("inventory and blocks are restored", () -> {
                context.waitFor(mc -> mc.player.getInventory().getItem(3).is(Items.DIAMOND));
                context.waitFor(mc -> mc.level.getBlockState(pos).is(Blocks.GOLD_BLOCK));
                checkStorage(context, world);
            });
        }
    }

    private static void checkTicks(ClientGameTestContext context, TestSingleplayerContext world) {
        int client = context.computeOnClient(mc -> mc.player.tickCount);
        int server = world.getServer().computeOnServer(MinecraftServer::getTickCount);
        long time = Util.getMillis();
        context.waitTicks(TICKS);
        assertEquals("client ticks", TICKS, context.computeOnClient(mc -> mc.player.tickCount) - client);
        assertEquals("server ticks", TICKS, world.getServer().computeOnServer(MinecraftServer::getTickCount) - server);
        assertEquals("milliseconds", TICKS * 50, Util.getMillis() - time);

        // the server must not tick on its own
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        assertEquals("server ticks", TICKS, world.getServer().computeOnServer(MinecraftServer::getTickCount) - server);
    }

    private static void checkMovement(ClientGameTestContext context, TestSingleplayerContext world) {
        Vec3 start = context.computeOnClient(mc -> mc.player.position());
        for (int i = 0; i < 20; i++) {
            context.getInput().holdKeyFor(options -> options.keyUp, 1);
            Vec3 client = context.computeOnClient(mc -> mc.player.position());
            Vec3 server = world.getServer().computeOnServer(_ -> world.getConnection().getServerPlayer().position());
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

    private static void assertEquals(String name, long expected, long actual) {
        if (actual != expected) {
            throw new AssertionError(name + ": expected " + expected + ", got " + actual);
        }
    }
}
