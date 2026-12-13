package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.NoWeatherConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiRegistry;

public class NoWeather implements Module {

    public static final NoWeather INSTANCE = new NoWeather();

    private final SettingHandle<NoWeatherConfig> settings = Settings.get(NoWeatherConfig.class);

    private NoWeather() {
        WebApiRegistry.INSTANCE.register("no-weather", settings, NoWeatherConfig.class);
    }

    public SettingHandle<NoWeatherConfig> getSettings() {
        return settings;
    }
}
