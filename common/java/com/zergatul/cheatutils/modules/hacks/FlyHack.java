package com.zergatul.cheatutils.modules.hacks;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.extensions.ServerboundMovePlayerPacketExtension;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.utils.PacketUtils;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class FlyHack implements Module {

    public static final FlyHack INSTANCE = new FlyHack();

    private final SettingHandle<FlyHackConfig> settings = Settings.get(FlyHackConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private boolean abilitiesOverridden;
    private boolean oldFlying;
    private float oldFlyingSpeed;
    private int tickCounter;
    private double lastY = Double.NaN;
    private boolean sendingBypass;

    private FlyHack() {
        Events.BeforeSendPacketClientThread.add(this::onClientPacket);
        Events.BeforePlayerAiStep.add(this::onBeforePlayerAiStep);
        Events.AfterPlayerAiStep.add(this::onAfterPlayerAiStep);
        Events.InGameTickEnd.add(this::onTickEnd);
        Events.LevelUnload.add(this::resetBypass);

        WebApiRegistry.INSTANCE.register("fly-hack", settings, FlyHackConfig.class);
    }

    public SettingHandle<FlyHackConfig> getSettings() {
        return settings;
    }

    private boolean onClientPacket(Connection connection, Packet<?> packet) {
        if (packet instanceof ServerboundMovePlayerPacket move && !sendingBypass) {
            FlyHackConfig config = settings.get();
            if (config.enabled()) {
                ((ServerboundMovePlayerPacketExtension) move).setOnGround_CU(config.onGroundFlag());
                if (move.hasPosition()) {
                    double y = move.getY(0);
                    // Natural descent clears the floating check, but gravity still accumulates on the server.
                    if (config.bypassMode() == FlyHackConfig.BypassMode.VANILLA_ANTI_FLY && y - lastY < -0.03125) {
                        tickCounter = 0;
                    }
                    lastY = y;
                }
            }
        }
        return true;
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

    private void resetBypass() {
        tickCounter = 0;
        lastY = Double.NaN;
    }

    private void onTickEnd() {
        FlyHackConfig config = settings.get();
        LocalPlayer player = mc.player;
        if (!config.enabled() || !config.bypassesEnabled() || player == null || player.isPassenger()) {
            resetBypass();
            return;
        }

        boolean jump = config.bypassMode() == FlyHackConfig.BypassMode.SERVER_JUMP;
        if (++tickCounter < (jump ? config.serverJumpInterval() : config.antiFlyInterval())) {
            return;
        }
        tickCounter = 0;

        if (!jump && !isOnAir(player)) {
            return;
        }

        // Vanilla already sent its tick end. Separate each additional position in 26.4.
        sendingBypass = true;
        try {
            if (jump) {
                // Establish ground before moving up, then finish with a drop so the last
                // movement leaves the server's floating check cleared.
                PacketUtils.send(player,
                        new ServerboundMovePlayerPacket.StatusOnly(true, false),
                        new ServerboundMovePlayerPacket.Pos(player.position().add(0, config.antiFlyDistance(), 0), false, false),
                        new ServerboundClientTickEndPacket(),
                        new ServerboundMovePlayerPacket.Pos(player.position(), config.onGroundFlag(), false),
                        new ServerboundClientTickEndPacket());
                lastY = player.getY();
            } else {
                lastY = player.getY() - config.antiFlyDistance();
                PacketUtils.send(player,
                        new ServerboundMovePlayerPacket.Pos(player.getX(), lastY, player.getZ(), config.onGroundFlag(), false),
                        new ServerboundClientTickEndPacket());
            }
        } finally {
            sendingBypass = false;
        }
    }

    // Match ServerGamePacketListenerImpl.noBlocksAround.
    private boolean isOnAir(LocalPlayer player) {
        AABB box = player.getBoundingBox().inflate(0.0625).expandTowards(0, -0.55, 0);
        return player.level().findBlocksIn(box).filterState(BlockBehaviour.BlockStateBase::isAir).allMatched();
    }
}