package com.zergatul.cheatutils.modules.hacks.fly;

import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.NullMarked;

@NullMarked
abstract class FlyBypass {

    protected final LocalPlayer player;
    protected final FlyHackConfig config;
    protected final boolean jump;
    private final int interval;
    private int ticks;
    protected double lastY;

    FlyBypass(LocalPlayer player, FlyHackConfig config) {
        this.player = player;
        this.config = config;
        jump = config.bypassMode() == FlyHackConfig.BypassMode.SERVER_JUMP;
        interval = jump ? config.serverJumpInterval() : config.antiFlyInterval();
        lastY = player.getY();
    }

    // A script can adjust flight speed every tick without interrupting the bypass.
    final boolean matches(LocalPlayer player, FlyHackConfig config) {
        return this.player == player &&
                this.config.sendExtraTickEndPackets() == config.sendExtraTickEndPackets() &&
                this.config.bypassMode() == config.bypassMode() &&
                this.config.antiFlyDistance() == config.antiFlyDistance() &&
                interval == (jump ? config.serverJumpInterval() : config.antiFlyInterval());
    }

    final void onPositionSent(double y) {
        lastY = y;
    }

    final void onMovement(ModifyPlayerMovementEvent event) {
        // Natural descent clears the floating check, but gravity still accumulates on the server.
        if (!jump && event.position.y - lastY < -0.03125) {
            ticks = 0;
        }
        ticks++;
        if (continueBypass(event) || ticks < interval) {
            return;
        }

        ticks = 0;
        if (jump || isOnAir()) {
            startBypass(event);
        }
    }

    protected abstract void startBypass(ModifyPlayerMovementEvent event);

    protected boolean continueBypass(ModifyPlayerMovementEvent event) {
        return false;
    }

    void onTickEnd() {}

    // Match ServerGamePacketListenerImpl.noBlocksAround.
    private boolean isOnAir() {
        AABB box = player.getBoundingBox().inflate(0.0625).expandTowards(0, -0.55, 0);
        return player.level().findBlocksIn(box).filterState(BlockBehaviour.BlockStateBase::isAir).allMatched();
    }
}