package com.zergatul.cheatutils.configs.utility;

public enum AimMode {

    /** Silently send action to server no matter what is current rotation */
    NONE,

    /** Send proper rotation to the server in the current tick, and then send action */
    INSTANT_AUTO,

    /** Emulates rotation with specified speed to the proper target rotation */
    CONTINUOUS_AUTO,

    /** Player controls the character as usual, action is performed automatically only if player is looking in proper direction */
    PLAYER,
}