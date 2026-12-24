package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.CrashReport;
import net.minecraft.server.MinecraftServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

/**
 * Integrated server runs on its own thread as usual, but starts next tick only when the test asks for it.
 * Between ticks the server believes it has spare time, so it keeps executing tasks: chunk loading, runOnServer.
 */
public final class ServerGate {

    private static final long CHECK_INTERVAL_MS = 50;

    private static final Object lock = new Object();
    private static volatile boolean requested;
    private static boolean ticking;
    private static boolean finished;
    private static volatile CrashReport crash;

    private ServerGate() {}

    // region Server thread, called by mixins

    public static boolean isTickRequested() {
        return requested;
    }

    public static void onTickStarted() {
        synchronized (lock) {
            // server runs few ticks on its own at startup
            ticking = requested;
            requested = false;
        }
    }

    public static void onTickFinished() {
        synchronized (lock) {
            if (ticking) {
                ticking = false;
                finished = true;
                lock.notifyAll();
            }
        }
    }

    public static void onCrash(CrashReport report) {
        crash = report;
    }

    // endregion

    static void reset() {
        synchronized (lock) {
            requested = false;
            ticking = false;
            finished = false;
            crash = null;
        }
    }

    static void tick(MinecraftServer server) {
        synchronized (lock) {
            finished = false;
            requested = true;
        }
        LockSupport.unpark(server.getRunningThread());

        long start = System.nanoTime();
        synchronized (lock) {
            while (!finished) {
                if (!server.isRunning() || crash != null) {
                    break;
                }
                Watchdog.checkServer(server, start);
                try {
                    lock.wait(CHECK_INTERVAL_MS);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throwIfCrashed();
    }

    static <T> T compute(MinecraftServer server, Supplier<T> supplier) {
        CompletableFuture<T> future = server.submit(supplier);
        long start = System.nanoTime();
        while (true) {
            try {
                return future.get(CHECK_INTERVAL_MS, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                throwIfCrashed();
                if (server.isStopped()) {
                    throw new AssertionError("Server is stopped");
                }
                Watchdog.checkServer(server, start);
            } catch (ExecutionException e) {
                throw GameTestRunner.sneakyThrow(e.getCause());
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static void throwIfCrashed() {
        CrashReport report = crash;
        if (report != null) {
            throw new AssertionError("Integrated server crashed: " + report.getTitle(), report.getException());
        }
    }
}