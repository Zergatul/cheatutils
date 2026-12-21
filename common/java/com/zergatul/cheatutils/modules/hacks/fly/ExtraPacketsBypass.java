package com.zergatul.cheatutils.modules.hacks.fly;

import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.utils.PacketUtils;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.jspecify.annotations.NullMarked;

@NullMarked
final class ExtraPacketsBypass extends FlyBypass {

    private boolean pending;

    ExtraPacketsBypass(LocalPlayer player, FlyHackConfig config) {
        super(player, config);
    }

    @Override
    protected void startBypass(ModifyPlayerMovementEvent event) {
        pending = true;
    }

    @Override
    void onTickEnd() {
        if (!pending) {
            return;
        }
        pending = false;

        // 1.21.11 accepts multiple positions per tick. Keep the shared config key for compatibility.
        if (jump) {
            PacketUtils.send(player,
                    new ServerboundMovePlayerPacket.StatusOnly(true, false),
                    new ServerboundMovePlayerPacket.Pos(player.position().add(0, config.antiFlyDistance(), 0), false, false),
                    new ServerboundMovePlayerPacket.Pos(player.position(), player.onGround(), false));
        } else {
            PacketUtils.send(player,
                    new ServerboundMovePlayerPacket.Pos(player.position().add(0, -config.antiFlyDistance(), 0), player.onGround(), false));
        }
    }
}