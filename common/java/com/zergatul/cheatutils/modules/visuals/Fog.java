package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.SetupFogEvent;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.configs.FogConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.SimpleModuleConfigWebApi;
import com.zergatul.cheatutils.web.WebApiRegistry;

public class Fog implements Module {

    public static final Fog instance = new Fog();

    private Fog() {
        Events.SetupFog.add(this::onSetupFog);

        WebApiRegistry.INSTANCE.register(new WebApi());
    }

    public void onSetupFog(SetupFogEvent event) {
        FogConfig config = ConfigStore.instance.getConfig().fogConfig;
        if (config.enabled && FogConfig.METHOD_MODIFY_FOG_DISTANCES.equals(config.method)) {
            event.setFogStart(10000);
            event.setFogEnd(1000000);
        }
    }

    private static final class WebApi extends SimpleModuleConfigWebApi<FogConfig> {

        public WebApi() {
            super("fog", FogConfig.class);
        }

        @Override
        protected FogConfig getConfig() {
            return ConfigStore.instance.getConfig().fogConfig;
        }

        @Override
        protected void setConfig(FogConfig config) {
            ConfigStore.instance.getConfig().fogConfig = config;
        }
    }
}