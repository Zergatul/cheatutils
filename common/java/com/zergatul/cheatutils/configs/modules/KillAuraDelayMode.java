package com.zergatul.cheatutils.configs.modules;

public enum KillAuraDelayMode {

    /** Attack every {@code attackTickInterval} ticks */
    CONST_DELAY,

    /** Attack when attack strength is fully restored, adjusted by {@code extraTicks} */
    COOLDOWN,
}