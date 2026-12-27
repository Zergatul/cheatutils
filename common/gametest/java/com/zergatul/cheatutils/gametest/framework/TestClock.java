package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.util.Util;

import java.util.concurrent.TimeUnit;

/**
 * Source of time for Minecraft. One tick is always 50 ms, no matter how fast ticks are running.
 * Toasts, fades and animations look the same in each run. System.nanoTime() still returns the real time.
 */
public final class TestClock {

    private static final long TICK_NANOS = TimeUnit.MILLISECONDS.toNanos(50);

    private static boolean realTime;
    private static long realStart;
    private static long time;

    private TestClock() {}

    static synchronized void install() {
        time = Util.getNanos();
        Util.setTimeSource(TestClock::now);
    }

    static synchronized void advance(int framesPerTick) {
        time += TICK_NANOS / framesPerTick;
    }

    /** Starting and stopping servers wait in loops for the next moment, they would never end in a stopped time. */
    public static synchronized void startRealTime() {
        if (!realTime) {
            realTime = true;
            realStart = System.nanoTime();
        }
    }

    public static synchronized void stopRealTime() {
        time = now();
        realTime = false;
    }

    private static synchronized long now() {
        return realTime ? time + System.nanoTime() - realStart : time;
    }
}