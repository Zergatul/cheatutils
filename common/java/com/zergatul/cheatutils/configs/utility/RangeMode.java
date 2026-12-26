package com.zergatul.cheatutils.configs.utility;

public enum RangeMode {

    /** Use actual range dependent on action and item */
    VANILLA,

    /** Use static range value */
    STATIC,

    /** Same as vanilla, but increased/decreased by specified threshold */
    THRESHOLD,
}