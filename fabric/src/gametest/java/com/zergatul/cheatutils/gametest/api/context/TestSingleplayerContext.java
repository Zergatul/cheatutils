package com.zergatul.cheatutils.gametest.api.context;

import com.zergatul.cheatutils.gametest.api.world.TestWorldSave;

public interface TestSingleplayerContext extends net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext {

    @Override
    TestWorldSave getWorldSave();

    /**
     * Gets the handle for the client level.
     *
     * <p>This method can be called from any thread.
     *
     * @return The handle for the client level
     */
    TestServerConnection getConnection();

    @Override
    TestServerContext getServer();
}
