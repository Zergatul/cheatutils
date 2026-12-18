package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.mixins.common.accessors.MinecraftAccessor;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MinimalClientTests {

    @BeforeAll
    public static void init() {
        ClientTestEnvironment.minecraft();
    }

    @Test
    public void constructorStopsAfterPublishingInstance() {
        Minecraft mc = ClientTestEnvironment.minecraft();
        assertSame(mc, Minecraft.getInstance());
        assertTrue(mc.isSameThread());
        // assigned later in the constructor
        assertNull(mc.gameDirectory);
        assertNull(mc.options);
        assertNull(mc.getSoundManager());
    }

    @Test
    public void modMixinsAreApplied() {
        assertInstanceOf(MinecraftAccessor.class, ClientTestEnvironment.minecraft());
    }
}
