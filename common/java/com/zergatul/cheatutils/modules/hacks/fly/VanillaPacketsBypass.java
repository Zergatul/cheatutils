package com.zergatul.cheatutils.modules.hacks.fly;

import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.jspecify.annotations.NullMarked;

@NullMarked
final class VanillaPacketsBypass extends FlyBypass {

    private enum State { IDLE, DROP, RESTORE }

    private State state = State.IDLE;

    VanillaPacketsBypass(LocalPlayer player, FlyHackConfig config) {
        super(player, config);
    }

    @Override
    protected void startBypass(ModifyPlayerMovementEvent event) {
        if (jump) {
            // The server needs to see ground immediately before the upward movement.
            // StatusOnly can precede vanilla's position without an extra tick end.
            player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, false));
            event.onGround = false;
            event.position = event.position.with(Direction.Axis.Y, Math.max(event.position.y, lastY + config.antiFlyDistance()));
            state = State.DROP;
        } else {
            drop(event);
        }
    }

    @Override
    protected boolean continueBypass(ModifyPlayerMovementEvent event) {
        switch (state) {
            case IDLE -> { return false; }
            case DROP -> drop(event);
            // Vanilla compares the real position against the modified yLast and sends the correction.
            case RESTORE -> state = State.IDLE;
        }
        return true;
    }

    private void drop(ModifyPlayerMovementEvent event) {
        // Preserve horizontal movement and any faster descent. While rising, the
        // offset must be relative to the last reported height, not the client's.
        event.position = event.position.with(Direction.Axis.Y, Math.min(event.position.y, lastY - config.antiFlyDistance()));
        state = State.RESTORE;
    }
}