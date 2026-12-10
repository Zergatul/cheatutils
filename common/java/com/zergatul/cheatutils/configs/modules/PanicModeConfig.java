package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.Sanitizable;

public record PanicModeConfig(
        boolean pauseModuleHooks,
        boolean pauseScripts,
        boolean cancelAsyncScripts,
        Boolean pauseVisuals,
        Boolean pauseMovement,
        Boolean pauseCombat,
        Boolean pauseAutomation,
        Boolean pauseWorld,
        Boolean pauseInterface,
        Boolean pauseGeneral
) implements ImmutableConfig, Sanitizable {

    public PanicModeConfig {
        // Missing fields in profiles written before category controls were introduced default to enabled.
        pauseVisuals = pauseVisuals == null || pauseVisuals;
        pauseMovement = pauseMovement == null || pauseMovement;
        pauseCombat = pauseCombat == null || pauseCombat;
        pauseAutomation = pauseAutomation == null || pauseAutomation;
        pauseWorld = pauseWorld == null || pauseWorld;
        pauseInterface = pauseInterface == null || pauseInterface;
        pauseGeneral = pauseGeneral == null || pauseGeneral;
    }

    public static PanicModeConfig defaults() {
        return new PanicModeConfig(true, true, true, true, true, true, true, true, true, true);
    }

    @Override
    public void sanitize() {}
}
