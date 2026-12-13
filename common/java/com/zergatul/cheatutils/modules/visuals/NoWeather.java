package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.configs.NoWeatherConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.SimpleModuleConfigWebApi;
import com.zergatul.cheatutils.web.WebApiRegistry;

public class NoWeather implements Module {

    public static final NoWeather INSTANCE = new NoWeather();

    private NoWeather() {
        WebApiRegistry.INSTANCE.register(new WebApi());
    }

    private static final class WebApi extends SimpleModuleConfigWebApi<NoWeatherConfig> {

        public WebApi() {
            super("no-weather", NoWeatherConfig.class);
        }

        @Override
        protected NoWeatherConfig getConfig() {
            return ConfigStore.instance.getConfig().noWeatherConfig;
        }

        @Override
        protected void setConfig(NoWeatherConfig config) {
            ConfigStore.instance.getConfig().noWeatherConfig = config;
        }
    }
}