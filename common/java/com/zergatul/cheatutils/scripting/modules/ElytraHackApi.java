package com.zergatul.cheatutils.scripting.modules;

import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.configs.ElytraHackConfig;
import com.zergatul.cheatutils.scripting.ApiType;
import com.zergatul.cheatutils.scripting.ApiVisibility;
import com.zergatul.scripting.MethodDescription;

@SuppressWarnings("unused")
public class ElytraHackApi extends ModuleApi<ElytraHackConfig> {

    @MethodDescription("Blocks per second.")
    public double getMaxSpeed() {
        return getConfig().maxSpeed;
    }

    @MethodDescription("Blocks per second squared while holding Jump or Sneak.")
    public double getVerticalAcceleration() {
        return getConfig().vanillaFlyVerticalAcceleration;
    }

    @MethodDescription("Blocks per second squared while holding Forward or Backward.")
    public double getHorizontalAcceleration() {
        return getConfig().vanillaFlyHorizontalAcceleration;
    }

    @MethodDescription("Blocks per second.")
    @ApiVisibility(ApiType.UPDATE)
    public void setMaxSpeed(double speed) {
        var config = getConfig();
        getConfig().maxSpeed = speed;
        config.validate();
        ConfigStore.instance.requestWrite();
    }

    @MethodDescription("Blocks per second squared while holding Jump or Sneak.")
    @ApiVisibility(ApiType.UPDATE)
    public void setVerticalAcceleration(double acceleration) {
        var config = getConfig();
        getConfig().vanillaFlyVerticalAcceleration = acceleration;
        config.validate();
        ConfigStore.instance.requestWrite();
    }

    @MethodDescription("Blocks per second squared while holding Forward or Backward.")
    @ApiVisibility(ApiType.UPDATE)
    public void setHorizontalAcceleration(double acceleration) {
        var config = getConfig();
        getConfig().vanillaFlyHorizontalAcceleration = acceleration;
        config.validate();
        ConfigStore.instance.requestWrite();
    }

    @Override
    protected ElytraHackConfig getConfig() {
        return ConfigStore.instance.getConfig().elytraHackConfig;
    }
}