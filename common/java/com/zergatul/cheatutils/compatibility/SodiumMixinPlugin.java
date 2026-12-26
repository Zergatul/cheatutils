package com.zergatul.cheatutils.compatibility;

public class SodiumMixinPlugin extends OptionalMixinPlugin {

    @Override
    protected String getModName() {
        return "Sodium";
    }

    @Override
    protected String getDetectionClassName() {
        return "me.jellysquid.mods.sodium.client.SodiumClientMod";
    }
}