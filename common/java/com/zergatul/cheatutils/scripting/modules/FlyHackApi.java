package com.zergatul.cheatutils.scripting.modules;

import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.modules.hacks.fly.FlyHack;
import com.zergatul.scripting.MethodDescription;

@SuppressWarnings("unused")
public class FlyHackApi extends SettingHandleApi<FlyHackConfig> {

    public FlyHackApi() {
        super(FlyHack.INSTANCE.getSettings());
    }

    @MethodDescription("Horizontal flight speed in blocks per second before sprinting. Vanilla default is 10.89.")
    public double getFlySpeed() {
        return getConfig().speedBlocksPerSecond();
    }

    @MethodDescription("Horizontal flight speed in blocks per second before sprinting. Vanilla default is 10.89.")
    public void setFlySpeed(double speed) {
        update(config -> config.withSpeedBlocksPerSecond((float) speed));
    }
}