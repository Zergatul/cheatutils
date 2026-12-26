package com.zergatul.cheatutils.modules.hacks;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.AntiHungerConfig;
import com.zergatul.cheatutils.controllers.BlockBreaking;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.hacks.fly.FlyHack;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class AntiHunger implements Module {

    public static final AntiHunger INSTANCE = new AntiHunger();

    private final SettingHandle<AntiHungerConfig> settings = Settings.get(AntiHungerConfig.class);
    private final Minecraft mc = Minecraft.getInstance();

    private AntiHunger() {
        Events.ModifyPlayerMovement.add(this::onModifyPlayerMovement);

        WebApiRegistry.INSTANCE.register("anti-hunger", settings, AntiHungerConfig.class);
    }

    public SettingHandle<AntiHungerConfig> getSettings() {
        return settings;
    }

    private void onModifyPlayerMovement(ModifyPlayerMovementEvent event) {
        if (!settings.get().enabled() || FlyHack.INSTANCE.getSettings().get().enabled() || NoFall.INSTANCE.isActive()) {
            return;
        }

        LocalPlayer player = mc.player;
        if (player == null || player.isFallFlying()) {
            return;
        }

        // Block breaking packets follow movement. Mining in the air is five times slower.
        if (!BlockBreaking.INSTANCE.isActive()) {
            event.onGround = false;
        }
    }
}