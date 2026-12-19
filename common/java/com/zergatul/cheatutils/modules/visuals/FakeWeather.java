package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.FakeWeatherConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

public class FakeWeather implements Module {

    public static final FakeWeather INSTANCE = new FakeWeather();

    private final SettingHandle<FakeWeatherConfig> settings = Settings.get(FakeWeatherConfig.class);
    private final Minecraft mc = Minecraft.getInstance();

    private FakeWeather() {
        Events.BeforeHandlePacketClientThread.add(this::onServerPacket);

        WebApiRegistry.INSTANCE.register("fake-weather", settings, FakeWeatherConfig.class);
        WebApiRegistry.INSTANCE.register(new SetTimeWebApi());
        WebApiRegistry.INSTANCE.register(new SetRainWebApi());
    }

    public SettingHandle<FakeWeatherConfig> getSettings() {
        return settings;
    }

    public void setTime(int value) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            if (mc.level == null) {
                return;
            }
            mc.level.getLevelData().setDayTime(value);
        });
    }

    public void setRain(float value) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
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

    private boolean onServerPacket(PacketListener listener, Packet<?> packet) {
        if (!settings.get().enabled()) {
            return true;
        }

        // known issue in NeoForge: ClientboundCustomSetTimePayload doesn't work with FakeWeather
        if (packet instanceof ClientboundSetTimePacket) {
            return false;
        }

        if (packet instanceof ClientboundGameEventPacket eventPacket) {
            ClientboundGameEventPacket.Type event = eventPacket.getEvent();
            if (event == ClientboundGameEventPacket.START_RAINING ||
                    event == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE ||
                    event == ClientboundGameEventPacket.STOP_RAINING) {
                return false;
            }
        }

        return true;
    }

    private static final class SetTimeWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "fake-weather-set-time";
        }

        @Override
        public String post(String body) {
            Request request = gson.fromJson(body, Request.class);
            FakeWeather.INSTANCE.setTime(request.value);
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
            FakeWeather.INSTANCE.setRain(request.value);
            return "{ \"ok\": true }";
        }

        public static class Request {
            public float value;
        }
    }
}