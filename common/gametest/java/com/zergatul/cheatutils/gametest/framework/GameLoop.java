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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Replaces the main loop of the client while tests are running. */
public final class GameLoop {

    // Ticks run as fast as possible, while HTTP requests, chunk compilation and other threads need real time.
    private static final long REAL_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);

    private static boolean active;
    private static int frameTicks;
    private static float frameDeltaTicks;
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

    /** Time since previous frame, zero when the frame does not advance the clock. */
    public static float getFrameDeltaTicks() {
        return frameDeltaTicks;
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
            frame(i == 1 ? 1 : 0, 1f / framesPerTick);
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
        frame(0, 0);
    }

    private void frame(int ticks, float deltaTicks) {
        assertClientThread();
        ServerGate.throwIfCrashed();
        Watchdog.beat();
        frameTicks = ticks;
        frameDeltaTicks = deltaTicks;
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

    /** Fails after the specified number of ticks. */
    int waitForTicks(BooleanSupplier condition, int timeout) {
        return waitFor(condition, timeout, 0);
    }

    /** Condition may depend on other threads: fails after both the specified number of ticks and 10 real seconds. */
    int waitForAsync(BooleanSupplier condition, int minTimeout) {
        return waitFor(condition, minTimeout, REAL_TIMEOUT_NANOS);
    }

    private int waitFor(BooleanSupplier condition, int timeout, long realTimeout) {
        assertClientThread();
        long start = System.nanoTime();
        int ticks = 0;
        while (!condition.getAsBoolean()) {
            if (ticks >= timeout && System.nanoTime() - start >= realTimeout) {
                throw new AssertionError("Condition is still false after " + ticks + " ticks");
            }
            tick();
            ticks++;
        }
        return ticks;
    }

    Path takeScreenshot(String name) {
        frame();
        CompletableFuture<NativeImage> result = new CompletableFuture<>();
        try {
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), result::complete);
            // Each frame resets the watchdog, even if the screenshot callback never runs.
            long start = System.nanoTime();
            while (!result.isDone()) {
                if (System.nanoTime() - start >= REAL_TIMEOUT_NANOS) {
                    throw new AssertionError("Timed out waiting for screenshot: " + name);
                }
                frame();
            }

            Path directory = mc.gameDirectory.toPath().resolve("screenshots");
            Path path = directory.resolve(String.format(Locale.ROOT, "%04d_%s.png", screenshots++, name));
            Files.createDirectories(directory);
            result.join().writeToFile(path);
            return path;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            // Also release images delivered after a timeout or a failed frame.
            result.thenAccept(NativeImage::close);
        }
    }

    void assertClientThread() {
        if (!mc.isSameThread()) {
            throw new IllegalStateException("Call it from the test, not from " + Thread.currentThread().getName());
        }
    }
}