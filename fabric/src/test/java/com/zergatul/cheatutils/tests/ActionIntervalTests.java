package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.ActionInterval;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ActionIntervalTests {

    @Test
    public void everyTick() {
        assertEquals("XXXXXX", run(1, 6));
    }

    @Test
    public void everySecondTick() {
        assertEquals("X.X.X.", run(2, 6));
    }

    @Test
    public void fractional() {
        // 2 uses per 3 ticks
        assertEquals("X.XX.XX.XX.", run(1.5, 11));
    }

    @Test
    public void idleDoesNotAccumulate() {
        ActionInterval interval = new ActionInterval(2);
        for (int i = 0; i < 10; i++) {
            assertTrue(interval.begin());
            interval.end(false);
        }
        // only one action after idle, no burst
        assertTrue(interval.begin());
        interval.end(true);
        assertFalse(interval.begin());
        interval.end(false);
        assertTrue(interval.begin());
    }

    private static String run(double intervalTicks, int ticks) {
        ActionInterval interval = new ActionInterval(intervalTicks);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < ticks; i++) {
            boolean ready = interval.begin();
            interval.end(ready);
            builder.append(ready ? 'X' : '.');
        }
        return builder.toString();
    }
}