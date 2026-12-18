package com.zergatul.cheatutils.modules.utilities;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.CoreConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.*;

import java.net.SocketException;

public class Core implements Module {

    public static final Core INSTANCE = new Core();

    private final SettingHandle<CoreConfig> settings = Settings.get(CoreConfig.class);

    private Core() {
        WebApiRegistry.INSTANCE.register(new SettingWebApi<>("core", settings::get, this::save, CoreConfig.class));
    }

    public SettingHandle<CoreConfig> getSettings() {
        return settings;
    }

    private void save(CoreConfig config) {
        if (!config.hasSameServerSettings(settings.get())) {
            try {
                HttpServerBinding.resolve(config);
            } catch (IllegalArgumentException | SocketException e) {
                throw new ApiException("Choose an IP address assigned to this computer.", HttpResponseCodes.BAD_REQUEST);
            }
        }
        settings.set(config);
    }
}