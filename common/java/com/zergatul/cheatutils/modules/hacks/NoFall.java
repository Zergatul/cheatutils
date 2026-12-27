package com.zergatul.cheatutils.modules.hacks;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.NoFallConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.hacks.fly.FlyHack;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;

public class NoFall implements Module {

    public static final NoFall INSTANCE = new NoFall();

    private final SettingHandle<NoFallConfig> settings = Settings.get(NoFallConfig.class);
    private final Minecraft mc = Minecraft.getInstance();

    private NoFall() {
        Events.ModifyPlayerMovement.add(this::onModifyPlayerMovement);

        WebApiRegistry.INSTANCE.register("no-fall", settings, NoFallConfig.class);
    }

    public SettingHandle<NoFallConfig> getSettings() {
        return settings;
    }

    public boolean isActive() {
        if (!settings.get().enabled() || mc.player == null) {
            return false;
        }

        return FlyHack.INSTANCE.getSettings().get().enabled() ||
                (!mc.player.isFallFlying() && mc.player.getDeltaMovement().y < -0.5);
    }

    private void onModifyPlayerMovement(ModifyPlayerMovementEvent event) {
        if (isActive()) {
            event.onGround = true;
        }
    }
}