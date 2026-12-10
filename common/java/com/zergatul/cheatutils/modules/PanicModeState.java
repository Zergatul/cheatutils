package com.zergatul.cheatutils.modules;

import com.zergatul.cheatutils.configs.modules.PanicModeConfig;

/** Shared runtime state used by event dispatchers and direct Minecraft hooks. */
public final class PanicModeState {

    private static volatile boolean active;
    private static volatile boolean pauseModuleHooks = true;
    private static volatile boolean pauseScripts = true;
    private static volatile boolean cancelAsyncScripts = true;
    private static volatile boolean pauseVisuals = true;
    private static volatile boolean pauseMovement = true;
    private static volatile boolean pauseCombat = true;
    private static volatile boolean pauseAutomation = true;
    private static volatile boolean pauseWorld = true;
    private static volatile boolean pauseInterface = true;
    private static volatile boolean pauseGeneral = true;

    private PanicModeState() {}

    /** Compatibility helper for direct module hooks that belong to the general category. */
    public static boolean isActive() {
        return shouldPause(PanicModeCategory.GENERAL);
    }

    public static boolean isActive(PanicModeCategory category) {
        return shouldPause(category);
    }

    public static boolean shouldPause(PanicModeCategory category) {
        if (!active || !pauseModuleHooks) {
            return false;
        }
        return switch (category) {
            case VISUALS -> pauseVisuals;
            case MOVEMENT -> pauseMovement;
            case COMBAT -> pauseCombat;
            case AUTOMATION -> pauseAutomation;
            case WORLD -> pauseWorld;
            case INTERFACE -> pauseInterface;
            case GENERAL -> pauseGeneral;
        };
    }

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
        pauseVisuals = config.pauseVisuals();
        pauseMovement = config.pauseMovement();
        pauseCombat = config.pauseCombat();
        pauseAutomation = config.pauseAutomation();
        pauseWorld = config.pauseWorld();
        pauseInterface = config.pauseInterface();
        pauseGeneral = config.pauseGeneral();
    }
}
