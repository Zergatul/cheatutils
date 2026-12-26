package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;

/** World exists until the end of the test. */
public final class TestWorldSave {

    private static final int LOAD_TIMEOUT = 1200;
    private static int counter;

    private final Minecraft mc;
    private final GameLoop loop;
    private final String id;

    private TestWorldSave(Minecraft mc, GameLoop loop) {
        this.mc = mc;
        this.loop = loop;
        this.id = "world" + ++counter;
    }

    static TestWorldSave create(Minecraft mc, GameLoop loop) {
        loop.assertClientThread();
        assertNoWorld(mc);
        return new TestWorldSave(mc, loop);
    }

    /** Opens saved world again, the same way as from the world selection screen. */
    public TestSingleplayerContext open() {
        loop.assertClientThread();
        assertNoWorld(mc);
        mc.createWorldOpenFlows().loadLevel(mc.screen, id);
        if (mc.getSingleplayerServer() == null) {
            throw new AssertionError("Cannot open saved world: " + describe(mc.screen));
        }
        return join();
    }

    String getId() {
        return id;
    }

    LevelStorageSource.LevelStorageAccess createAccess() throws IOException {
        return mc.getLevelSource().createAccess(id);
    }

    TestSingleplayerContext join() {
        loop.waitForAsync(() -> mc.level != null && mc.player != null && !(mc.screen instanceof LevelLoadingScreen) && !(mc.screen instanceof ReceivingLevelScreen), LOAD_TIMEOUT);
        return new TestSingleplayerContext(mc, loop, this);
    }

    private static void assertNoWorld(Minecraft mc) {
        if (mc.getSingleplayerServer() != null || mc.level != null) {
            throw new IllegalStateException("Close previous world first");
        }
    }

    static String describe(Screen screen) {
        return screen == null ? "no screen" : screen.getClass().getSimpleName() + " \"" + screen.getNarrationMessage().getString() + "\"";
    }
}