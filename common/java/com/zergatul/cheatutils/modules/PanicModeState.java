package com.zergatul.cheatutils.modules;

/** Shared runtime state used by event dispatchers and direct Minecraft hooks. */
public final class PanicModeState {

    private static volatile boolean active;

    private PanicModeState() {}

    public static boolean isActive() {
        return active;
    }

    static void setActive(boolean value) {
        active = value;
    }
}
