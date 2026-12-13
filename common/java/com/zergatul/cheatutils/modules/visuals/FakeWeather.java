package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.configs.FakeWeatherConfig;
import com.zergatul.cheatutils.controllers.NetworkPacketsController;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.SimpleModuleConfigWebApi;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

public class FakeWeather implements Module {

    public static FakeWeather instance = new FakeWeather();

    private static final Minecraft mc = Minecraft.getInstance();

    private FakeWeather() {
        NetworkPacketsController.instance.addServerPacketHandler(this::onServerPacket);

        WebApiRegistry.INSTANCE.register(new ConfigWebApi());
        WebApiRegistry.INSTANCE.register(new SetTimeWebApi());
        WebApiRegistry.INSTANCE.register(new SetRainWebApi());
    }

    public void setTime(int value) {
        ClientTickEndExecutor.instance.execute(() -> {
            if (mc.level == null) {
                return;
            }
            mc.level.getLevelData().setDayTime(value);
        });
    }

    public void setRain(float value) {
        ClientTickEndExecutor.instance.execute(() -> {
            if (mc.level == null) {
                return;
            }
            if (value <= 0) {
                mc.level.getLevelData().setRaining(false);
                mc.level.setRainLevel(0);
            } else {
                mc.level.getLevelData().setRaining(true);
                mc.level.setRainLevel(Math.min(value, 1));
            }
        });
    }

    private void onServerPacket(NetworkPacketsController.ServerPacketArgs args) {
        if (ConfigStore.instance.getConfig().fakeWeatherConfig.enabled) {
            if (args.packet instanceof ClientboundSetTimePacket) {
                args.skip = true;
            }
            if (args.packet instanceof ClientboundGameEventPacket packet) {
                if (packet.getEvent() == ClientboundGameEventPacket.START_RAINING) {
                    args.skip = true;
                }
                if (packet.getEvent() == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE) {
                    args.skip = true;
                }
                if (packet.getEvent() == ClientboundGameEventPacket.STOP_RAINING) {
                    args.skip = true;
                }
            }
        }
    }

    private static final class ConfigWebApi extends SimpleModuleConfigWebApi<FakeWeatherConfig> {

        public ConfigWebApi() {
            super("fake-weather", FakeWeatherConfig.class);
        }

        @Override
        protected FakeWeatherConfig getConfig() {
            return ConfigStore.instance.getConfig().fakeWeatherConfig;
        }

        @Override
        protected void setConfig(FakeWeatherConfig config) {
            ConfigStore.instance.getConfig().fakeWeatherConfig = config;
        }
    }

    private static final class SetTimeWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "fake-weather-set-time";
        }

        @Override
        public String post(String body) {
            Request request = gson.fromJson(body, Request.class);
            FakeWeather.instance.setTime(request.value);
            return "{ \"ok\": true }";
        }

        public static class Request {
            public int value;
        }
    }

    private static final class SetRainWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "fake-weather-set-rain";
        }

        @Override
        public String post(String body) {
            Request request = gson.fromJson(body, Request.class);
            FakeWeather.instance.setRain(request.value);
            return "{ \"ok\": true }";
        }

        public static class Request {
            public float value;
        }
    }
}