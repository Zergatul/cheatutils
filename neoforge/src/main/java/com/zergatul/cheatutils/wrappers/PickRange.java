package com.zergatul.cheatutils.wrappers;

import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.modules.hacks.Reach;

public class PickRange {

    public static double get() {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideReachDistance()) {
            return config.reachDistance();
        } else {
            return 4.5;
        }
    }
}
