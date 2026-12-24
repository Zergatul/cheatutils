package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class TestSingleplayerContext implements AutoCloseable {

    private final Minecraft mc;
    private final GameLoop loop;
    private final TestWorldSave save;
    private final TestServerContext server;
    private final TestServerConnection connection;

    TestSingleplayerContext(Minecraft mc, ClientGameTestContext context, GameLoop loop, TestWorldSave save) {
        this.mc = mc;
        this.loop = loop;
        this.save = save;
        this.server = new TestServerContext(mc.getSingleplayerServer(), loop);
        this.connection = new TestServerConnection(mc, context, loop, server);
    }

    public TestWorldSave getWorldSave() {
        return save;
    }

    public TestServerContext getServer() {
        return server;
    }

    public TestServerConnection getConnection() {
        return connection;
    }

    /** Saves the world and returns to the title screen. */
    @Override
    public void close() {
        loop.assertClientThread();
        if (mc.level == null) {
            throw new AssertionError("Client left the world before the end of the test: " + TestWorldSave.describe(mc.gui.screen()));
        }
        mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
        ServerGate.throwIfCrashed();
    }
}