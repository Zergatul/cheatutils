package com.zergatul.cheatutils.configs.utility;

public enum AimMode {

    /** Silently send action to server no matter what is current rotation */
    NONE,

    /** Send proper rotation to the server in the current tick, and then send action. Player view doesn't change */
    INSTANT,

    /** Rotate server side rotation with specified speed towards the target. Player view doesn't change */
    CONTINUOUS_SILENT,

    /** Rotate player view with specified speed towards the target */
    CONTINUOUS_VISIBLE,

    /** Player controls the character as usual, action is performed automatically only if player is looking in proper direction */
    MANUAL,
}