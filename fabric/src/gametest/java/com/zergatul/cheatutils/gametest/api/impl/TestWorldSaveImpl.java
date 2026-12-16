package com.zergatul.cheatutils.gametest.api.impl;

import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.api.world.TestWorldSave;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.nio.file.Path;

final class TestWorldSaveImpl implements TestWorldSave {

    private final net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave delegate;
    private final ClientGameTestContext context;

    TestWorldSaveImpl(net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave delegate, ClientGameTestContext context) {
        this.delegate = delegate;
        this.context = context;
    }

    @Override
    public Path getSaveDirectory() {
        return delegate.getSaveDirectory();
    }

    @Override
    public TestSingleplayerContext open() {
        return new TestSingleplayerContextImpl(delegate.open(), context);
    }
}
