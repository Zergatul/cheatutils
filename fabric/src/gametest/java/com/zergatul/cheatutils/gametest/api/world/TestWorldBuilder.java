package com.zergatul.cheatutils.gametest.api.world;

import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

import java.util.function.Consumer;

public interface TestWorldBuilder extends net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldBuilder {

    @Override
    TestWorldBuilder setUseConsistentSettings(boolean useConsistentSettings);

    @Override
    TestWorldBuilder adjustSettings(Consumer<WorldCreationUiState> settingsAdjuster);

    @Override
    TestSingleplayerContext create();
}
