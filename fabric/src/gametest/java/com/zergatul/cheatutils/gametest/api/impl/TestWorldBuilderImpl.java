package com.zergatul.cheatutils.gametest.api.impl;

import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.api.world.TestWorldBuilder;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

import java.util.Properties;
import java.util.function.Consumer;

final class TestWorldBuilderImpl implements TestWorldBuilder {

    private final net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldBuilder delegate;
    private final ClientGameTestContext context;

    TestWorldBuilderImpl(net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldBuilder delegate, ClientGameTestContext context) {
        this.delegate = delegate;
        this.context = context;
    }

    @Override
    public TestWorldBuilder setUseConsistentSettings(boolean useConsistentSettings) {
        delegate.setUseConsistentSettings(useConsistentSettings);
        return this;
    }

    @Override
    public TestWorldBuilder adjustSettings(Consumer<WorldCreationUiState> settingsAdjuster) {
        delegate.adjustSettings(settingsAdjuster);
        return this;
    }

    @Override
    public TestSingleplayerContext create() {
        return new TestSingleplayerContextImpl(delegate.create(), context);
    }

    @Override
    public TestDedicatedServerContext createServer(Properties serverProperties) {
        return delegate.createServer(serverProperties);
    }
}
