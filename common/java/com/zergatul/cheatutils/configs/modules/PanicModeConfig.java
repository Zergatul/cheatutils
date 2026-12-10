package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.Sanitizable;

public record PanicModeConfig(
        boolean pauseModuleHooks,
        boolean pauseScripts,
        boolean cancelAsyncScripts
) implements ImmutableConfig, Sanitizable {

    public static PanicModeConfig defaults() {
        return new PanicModeConfig(true, true, true);
    }

    @Override
    public void sanitize() {}
}
