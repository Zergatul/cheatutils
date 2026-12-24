package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;

import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Tests are usually started by agents. Nobody is there to close the game when it hangs. */
final class Watchdog {

    private static final long SERVER_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final long GAME_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(120);

    // breakpoints look like a hang
    private static final boolean DEBUGGER = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
            .anyMatch(argument -> argument.contains("jdwp"));

    private static volatile long lastBeat;

    private Watchdog() {}

    static void start(Consumer<String> onHang) {
        beat();
        if (DEBUGGER) {
            return;
        }

        Thread game = Thread.currentThread();
        Thread thread = new Thread(() -> {
            while (System.nanoTime() - lastBeat < GAME_TIMEOUT_NANOS) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
            }

            StringBuilder dump = new StringBuilder("Game does not respond\n");
            append(dump, game, game.getStackTrace()); // Gradle prints only the beginning
            Thread.getAllStackTraces().forEach((other, stack) -> append(dump, other, stack));
            LogManager.getLogger(Watchdog.class).fatal(dump);
            onHang.accept(dump.toString());
            LogManager.shutdown();
            Runtime.getRuntime().halt(1);
        }, "Game Test Watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    static void beat() {
        lastBeat = System.nanoTime();
    }

    static void checkServer(MinecraftServer server, long start) {
        if (!DEBUGGER && System.nanoTime() - start > SERVER_TIMEOUT_NANOS) {
            StringBuilder message = new StringBuilder("Integrated server does not respond\n");
            append(message, server.getRunningThread(), server.getRunningThread().getStackTrace());
            throw new AssertionError(message.toString());
        }
    }

    private static void append(StringBuilder builder, Thread thread, StackTraceElement[] stack) {
        builder.append('"').append(thread.getName()).append("\" ").append(thread.getState()).append('\n');
        for (StackTraceElement element : stack) {
            builder.append("    at ").append(element).append('\n');
        }
    }
}