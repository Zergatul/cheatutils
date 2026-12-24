package com.zergatul.cheatutils.gametest.framework;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.zergatul.cheatutils.gametest.mixins.MinecraftLoopAccessor;
import com.zergatul.cheatutils.gametest.mixins.ServerConnectionAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Replaces the main loop of the client while tests are running. */
public final class GameLoop {

    // Ticks run as fast as possible, while HTTP requests, chunk compilation and other threads need real time.
    private static final long MIN_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);

    private static boolean active;
    private static int frameTicks;
    private static float framePartialTick = 1;

    private final Minecraft mc;
    private int framesPerTick = 1;
    private int screenshots;

    GameLoop(Minecraft mc) {
        this.mc = mc;
        active = true;
    }

    public static boolean isActive() {
        return active;
    }

    /** Number of ticks current frame should run. Used instead of the real time passed since last frame. */
    public static int getFrameTicks() {
        return frameTicks;
    }

    /** Partial tick 1 renders entities exactly where they are after the tick. */
    public static float getFramePartialTick() {
        return framePartialTick;
    }

    void setFramesPerTick(int value) {
        framesPerTick = value;
    }

    /** Order is important. Effects of client actions are visible on the server after one tick. */
    void tick() {
        for (int i = 1; i <= framesPerTick; i++) {
            framePartialTick = (float) i / framesPerTick;
            TestClock.advance(framesPerTick);
            frame(i == 1 ? 1 : 0);
        }

        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            sync(server, true);
            ServerGate.tick(server);
            sync(server, false);
        }
    }

    /** Handles received packets and renders without advancing ticks. */
    void frame() {
        frame(0);
    }

    private void frame(int ticks) {
        assertClientThread();
        ServerGate.throwIfCrashed();
        Watchdog.beat();
        frameTicks = ticks;
        MinecraftLoopAccessor accessor = (MinecraftLoopAccessor) mc;
        // pumpEvents keeps the window responsive, but drops real keyboard and mouse input
        RenderSystem.pumpEvents(accessor.getSdlEventHandler_Test());
        accessor.runTick_Test(true);
    }

    /** After this call all packets sent before are waiting for the next tick of the receiver. */
    private void sync(IntegratedServer server, boolean toServer) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (mc.getConnection() == null || players.isEmpty()) {
            return; // login is asynchronous, and nobody depends on its timings
        }

        Connection client = mc.getConnection().getConnection();
        Connection remote = ((ServerConnectionAccessor) players.getFirst().connection).getConnection_Test();
        if (toServer) {
            NetworkBarrier.await(client, remote);
        } else {
            NetworkBarrier.await(remote, client);
        }
    }

    int waitFor(BooleanSupplier condition, int timeout) {
        assertClientThread();
        long start = System.nanoTime();
        int ticks = 0;
        while (!condition.getAsBoolean()) {
            if (ticks >= timeout && System.nanoTime() - start >= MIN_TIMEOUT_NANOS) {
                throw new AssertionError("Condition is still false after " + ticks + " ticks");
            }
            tick();
            ticks++;
        }
        return ticks;
    }

    Path takeScreenshot(String name) {
        frame();
        NativeImage[] result = new NativeImage[1];
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> result[0] = image);
        while (result[0] == null) {
            frame();
        }

        Path directory = mc.gameDirectory.toPath().resolve("screenshots");
        Path path = directory.resolve(String.format(Locale.ROOT, "%04d_%s.png", screenshots++, name));
        try (NativeImage image = result[0]) {
            Files.createDirectories(directory);
            image.writeToFile(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return path;
    }

    void assertClientThread() {
        if (!mc.isSameThread()) {
            throw new IllegalStateException("Call it from the test, not from " + Thread.currentThread().getName());
        }
    }
}