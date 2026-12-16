package com.zergatul.cheatutils.gametest.api.context;

import com.zergatul.cheatutils.gametest.api.TestInput;
import com.zergatul.cheatutils.gametest.api.world.TestWorldBuilder;

public interface ClientGameTestContext extends net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext {

    @Override
    TestInput getInput();

    @Override
    TestWorldBuilder worldBuilder();
}
