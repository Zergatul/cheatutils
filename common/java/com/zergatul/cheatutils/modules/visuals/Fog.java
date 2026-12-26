package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.SetupFogEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.FogConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiRegistry;

public class Fog implements Module {

    public static final Fog INSTANCE = new Fog();

    private final SettingHandle<FogConfig> settings = Settings.get(FogConfig.class);

    private Fog() {
        Events.SetupFog.add(this::onSetupFog);

        WebApiRegistry.INSTANCE.register("fog", settings, FogConfig.class);
    }

    public SettingHandle<FogConfig> getSettings() {
        return settings;
    }

    public void onSetupFog(SetupFogEvent event) {
        FogConfig config = settings.get();
        if (config.enabled() && FogConfig.METHOD_MODIFY_FOG_DISTANCES.equals(config.method())) {
            event.setFogStart(10000);
            event.setFogEnd(1000000);
        }
    }
}