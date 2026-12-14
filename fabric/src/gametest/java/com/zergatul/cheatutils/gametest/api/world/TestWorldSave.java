package com.zergatul.cheatutils.gametest.api.world;

import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;

public interface TestWorldSave extends net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave {

    @Override
    TestSingleplayerContext open();
}
