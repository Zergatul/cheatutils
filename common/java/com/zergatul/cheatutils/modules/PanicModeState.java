package com.zergatul.cheatutils.modules;

import com.zergatul.cheatutils.configs.modules.PanicModeConfig;

/** Shared runtime state used by event dispatchers and direct Minecraft hooks. */
public final class PanicModeState {

    private static volatile boolean active;
    private static volatile boolean pauseModuleHooks = true;
    private static volatile boolean pauseScripts = true;
    private static volatile boolean cancelAsyncScripts = true;

    private PanicModeState() {}

    /** True when Panic Mode is enabled and its module/event-hook suspension option is selected. */
    public static boolean isActive() {
        return active && pauseModuleHooks;
    }

    /** Raw Panic Mode state, independent of the selected suspension options. */
    public static boolean isEnabled() {
        return active;
    }

    public static boolean shouldBlockScripts() {
        return active && pauseScripts;
    }

    public static boolean shouldCancelAsyncScripts() {
        return active && pauseScripts && cancelAsyncScripts;
    }

    static void setActive(boolean value) {
        active = value;
    }

    static void configure(PanicModeConfig config) {
        pauseModuleHooks = config.pauseModuleHooks();
        pauseScripts = config.pauseScripts();
        cancelAsyncScripts = config.cancelAsyncScripts();
    }
}
