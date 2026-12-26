package com.zergatul.cheatutils.modules.hacks.fly;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class FlyHack implements Module {

    public static final FlyHack INSTANCE = new FlyHack();

    private final SettingHandle<FlyHackConfig> settings = Settings.get(FlyHackConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private boolean abilitiesOverridden;
    private boolean oldFlying;
    private float oldFlyingSpeed;
    private @Nullable FlyBypass bypass;

    private FlyHack() {
        Events.BeforePlayerAiStep.add(this::onBeforePlayerAiStep);
        Events.AfterPlayerAiStep.add(this::onAfterPlayerAiStep);
        // The upward part of Server Jump must override No Fall.
        Events.ModifyPlayerMovement.add(this::onMovement, 100);
        // Track movement after script cancellation but before Blink,
        // which replays buffered packets without triggering events again.
        Events.BeforeSendPacketClientThread.add(this::onClientPacket, 2500);
        Events.InGameTickEnd.add(this::onTickEnd);
        Events.LevelUnload.add(() -> bypass = null);
        Events.BeforeHandlePacketClientThread.add((listener, packet) -> {
            if (packet instanceof ClientboundPlayerPositionPacket) {
                bypass = null;
            }
            return true;
        });

        WebApiRegistry.INSTANCE.register("fly-hack", settings, FlyHackConfig.class);
    }

    public SettingHandle<FlyHackConfig> getSettings() {
        return settings;
    }

    private void onMovement(ModifyPlayerMovementEvent event) {
        FlyHackConfig config = settings.get();
        LocalPlayer player = mc.player;
        if (player == null || player.isPassenger() || !config.enabled() || !config.bypassesEnabled()) {
            bypass = null;
            return;
        }

        if (bypass == null || !bypass.matches(player, config)) {
            bypass = config.sendExtraTickEndPackets() ?
                    new ExtraPacketsBypass(player, config) :
                    new VanillaPacketsBypass(player, config);
        }
        bypass.onMovement(event);
    }

    private boolean onClientPacket(Connection connection, Packet<?> packet) {
        if (bypass != null && packet instanceof ServerboundMovePlayerPacket move && move.hasPosition()) {
            bypass.onPositionSent(move.getY(0));
        }
        return true;
    }

    private void onTickEnd() {
        if (bypass == null) {
            return;
        }

        FlyHackConfig config = settings.get();
        if (mc.player == null || mc.player.isPassenger() || !config.enabled() || !config.bypassesEnabled() ||
                !bypass.matches(mc.player, config)) {
            bypass = null;
            return;
        }
        bypass.onTickEnd();
    }

    private void onBeforePlayerAiStep() {
        assert mc.player != null;

        FlyHackConfig config = settings.get();
        if (config.enabled()) {
            LocalPlayer player = mc.player;

            oldFlying = player.getAbilities().flying;
            oldFlyingSpeed = player.getAbilities().getFlyingSpeed();

            player.getAbilities().flying = true;
            player.getAbilities().setFlyingSpeed(config.abilitySpeed());

            abilitiesOverridden = true;
        }
    }

    private void onAfterPlayerAiStep() {
        assert mc.player != null;

        if (abilitiesOverridden) {
            LocalPlayer player = mc.player;
            player.getAbilities().flying = oldFlying;
            player.getAbilities().setFlyingSpeed(oldFlyingSpeed);
            abilitiesOverridden = false;
        }
    }
}