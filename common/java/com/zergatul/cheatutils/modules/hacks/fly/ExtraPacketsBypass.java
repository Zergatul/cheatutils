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

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        if (jump) {
            PacketUtils.send(player,
                    new ServerboundMovePlayerPacket.StatusOnly(true),
                    new ServerboundMovePlayerPacket.Pos(x, y + config.antiFlyDistance(), z, false),
                    new ServerboundMovePlayerPacket.Pos(x, y, z, player.onGround()));
        } else {
            PacketUtils.send(player,
                    new ServerboundMovePlayerPacket.Pos(x, y - config.antiFlyDistance(), z, player.onGround()));
        }
    }
}
