package com.zergatul.cheatutils.controllers;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.FastBreakConfig;
import com.zergatul.cheatutils.mixins.common.accessors.MultiPlayerGameModeAccessor;
import com.zergatul.cheatutils.modules.automation.AutoTool;
import com.zergatul.cheatutils.modules.hacks.FastBreak;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Owner of vanilla block breaking state for modules. {@link net.minecraft.client.multiplayer.MultiPlayerGameMode} can
 * break only one block, and starting another block resets progress, so unlike {@link FakeRotation} ownership is kept
 * between ticks until owner releases it or the block is broken.
 * <p>
 * Ownership is a lease: owner must call {@link #claim}, {@link #breakBlock} or {@link #hold} every tick, otherwise
 * ownership expires at the start of the next tick and breaking is aborted. Disabled module, stopped script or exception
 * can't leave breaking stuck this way.
 * <p>
 * Owner claims breaking before player position packet, and breaks after it. Modules which change that packet see
 * {@link #isActive()} in the tick of the first hit: break packets go after position packet, unlike vanilla, so server
 * checks them with position packet values, for example spoofed {@code onGround} of Anti Hunger.
 * <p>
 * Player wins: while attack key is held, owner is dropped and vanilla mining works as usual.
 */
@NullMarked
public class BlockBreaking {

    public static final BlockBreaking INSTANCE = new BlockBreaking();

    /**
     * Position outside of any world, never equal to a target. Vanilla initial value (-1, -1, -1) is a real position,
     * vanilla relies on {@code isDestroying} check in {@code startDestroyBlock}, but here it would match the target.
     */
    private static final BlockPos NO_TARGET = new BlockPos(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);

    private final Minecraft mc = Minecraft.getInstance();
    private @Nullable Object owner;
    private boolean renewed;

    private BlockBreaking() {
        Events.InGameTickStart.add(this::onTickStart);
        Events.LevelUnload.add(this::onLevelUnload);
    }

    /** Planning check: {@link #breakBlock} won't return {@link Result#DENIED} in this tick */
    public boolean canBreak(Object owner) {
        return !isPlayerMining() && (this.owner == null || this.owner == owner);
    }

    /**
     * Takes ownership for this tick, call before player position packet is sent (in {@code AfterPlayerAiStep})
     * when {@link #breakBlock} will be called in this tick
     * @return {@code false} when another module or player is breaking
     */
    public boolean claim(Object owner) {
        if (!canBreak(owner)) {
            return false;
        }
        this.owner = owner;
        renewed = true;
        return true;
    }

    /**
     * Starts or continues breaking, the same way as vanilla when attack is held: {@code continueDestroyBlock} sends
     * selected item to the server, waits destroy delay after the previous block (disabled by Fast Break), and starts
     * breaking when target is new. Unlike vanilla attack key, target is new for every break which is not in progress,
     * including the same position after abort. Call after rotation packet was sent, so server gets the rotation used
     * for the hit.
     * Item in main hand must be selected before the call, changing item resets progress.
     */
    public Result breakBlock(Object owner, BlockPos pos, Direction face) {
        if (!canBreak(owner)) {
            return Result.DENIED;
        }

        assert mc.player != null;
        assert mc.gameMode != null;

        this.owner = owner;
        renewed = true;

        MultiPlayerGameModeAccessor accessor = (MultiPlayerGameModeAccessor) mc.gameMode;
        if (!pos.equals(accessor.getDestroyBlockPos_CU())) {
            // startDestroyBlock would abort it
            dropBrokenTarget();
        }
        if (!mc.gameMode.isDestroying()) {
            // stopDestroyBlock and finished break keep position and item, sameDestroyTarget doesn't check isDestroying,
            // so continueDestroyBlock would add progress to the same position without START packet
            accessor.setDestroyBlockPos_CU(NO_TARGET);
        }

        // the same condition as in MixinMultiPlayerGameMode, which resets the delay at the start of continueDestroyBlock
        FastBreakConfig fastBreak = FastBreak.INSTANCE.getSettings().get();
        boolean waiting = accessor.getDestroyDelay_CU() > 0 && !(fastBreak.enabled() && fastBreak.disableDestroyDelay());

        AutoTool.INSTANCE.enterSkipMode();
        boolean swing = mc.gameMode.continueDestroyBlock(pos, face);
        AutoTool.INSTANCE.exitSkipMode();

        // same as vanilla continueAttack
        if (swing) {
            mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
            mc.player.connection.send(ServerboundPunchPacket.INSTANCE);
        }

        if (waiting) {
            return Result.WAITING;
        }

        if (mc.gameMode.isDestroying() && pos.equals(accessor.getDestroyBlockPos_CU())) {
            return Result.IN_PROGRESS;
        }

        // broken, instantly or by this progress step; restricted actions (adventure mode) also end up here
        clear();
        return Result.DONE;
    }

    /** Keeps ownership in a tick without progress, for example when rotation is not on target */
    public boolean hold(Object owner) {
        if (this.owner != owner || isPlayerMining()) {
            return false;
        }
        renewed = true;
        return true;
    }

    /** Stops breaking if owner holds it, server gets abort */
    public void release(Object owner) {
        if (this.owner != owner) {
            return;
        }
        dropBrokenTarget();
        if (mc.gameMode != null && mc.gameMode.isDestroying()) {
            mc.gameMode.stopDestroyBlock();
        }
        clear();
    }

    /** Vanilla {@code continueAttack} must not run, it calls {@code stopDestroyBlock} every tick attack is not held */
    public boolean isActive() {
        return owner != null && !isPlayerMining();
    }

    /**
     * Client can predict progress for a block which server breaks instantly, for example when attributes server sends
     * to the client (Efficiency) are not updated yet after tool switch. Block is gone, but client still breaks it.
     * Abort for it would mismatch block server tracks, server logs "Mismatch in destroy block pos". Drops it without
     * packets, the same as vanilla {@code continueDestroyBlock} does when target became air.
     */
    private void dropBrokenTarget() {
        if (mc.level == null || mc.gameMode == null || !mc.gameMode.isDestroying()) {
            return;
        }
        MultiPlayerGameModeAccessor accessor = (MultiPlayerGameModeAccessor) mc.gameMode;
        if (mc.level.getBlockState(accessor.getDestroyBlockPos_CU()).isAir()) {
            accessor.setIsDestroying_CU(false);
        }
    }

    private boolean isPlayerMining() {
        return mc.options.keyAttack.isDown();
    }

    private void onTickStart() {
        Object owner = this.owner;
        if (owner != null && isPlayerMining()) {
            // runs before vanilla handles attack key, owner loses breaking state without abort,
            // so later release by the owner can't stop the player's own break
            clear();
            return;
        }

        if (owner != null && !renewed) {
            // lease expired
            release(owner);
        }
        renewed = false;
    }

    private void onLevelUnload() {
        clear();
    }

    private void clear() {
        owner = null;
        renewed = false;
    }

    public enum Result {
        /** destroy delay after the previous block, breaking is not started yet */
        WAITING,
        IN_PROGRESS,
        DONE,
        /** another module or player is breaking */
        DENIED
    }
}