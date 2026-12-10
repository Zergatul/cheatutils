package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.Sanitizable;

public record PanicModeConfig(
        boolean pauseModuleHooks,
        boolean pauseScripts,
        boolean cancelAsyncScripts,
        boolean pauseVisuals,
        boolean pauseMovement,
        boolean pauseCombat,
        boolean pauseAutomation,
        boolean pauseWorld,
        boolean pauseInterface,
        boolean pauseGeneral
) implements ImmutableConfig, Sanitizable {

    public static PanicModeConfig defaults() {
        return new PanicModeConfig(true, true, true, true, true, true, true, true, true, true);
    }

    @Override
    public void sanitize() {}
}
