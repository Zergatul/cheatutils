package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.calculators.TicksOnTarget;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TicksOnTargetTests {

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void countsPreviousTicksOnSameTarget() {
        MockPlayer target = new MockPlayer(MockLevel.create(), "Target");
        TicksOnTarget ticks = new TicksOnTarget();

        assertEquals(0, ticks.update(target));
        assertEquals(1, ticks.update(target));
        assertEquals(2, ticks.update(target));
    }

    @Test
    public void resetsOnMiss() {
        MockPlayer target = new MockPlayer(MockLevel.create(), "Target");
        TicksOnTarget ticks = new TicksOnTarget();

        ticks.update(target);
        ticks.update(target);
        assertEquals(0, ticks.update(null));
        assertEquals(0, ticks.update(target));
        assertEquals(1, ticks.update(target));
    }

    @Test
    public void resetsOnTargetChange() {
        MockLevel level = MockLevel.create();
        MockPlayer first = new MockPlayer(level, "First");
        MockPlayer second = new MockPlayer(level, "Second");
        TicksOnTarget ticks = new TicksOnTarget();

        ticks.update(first);
        ticks.update(first);
        assertEquals(0, ticks.update(second));
        assertEquals(1, ticks.update(second));
    }
}