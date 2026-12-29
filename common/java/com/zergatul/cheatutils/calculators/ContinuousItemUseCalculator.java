package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.blocks.itemuse.ItemUsePositions;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Item use counterpart of {@link ContinuousRotationAttackTargetCalculator}. Rotates towards rotation found by
 * {@link HitAreaAimCalculator} with limited speed every tick, item is used when rotation sent to the server is on target
 * for {@code requiredTicksOnTarget} previous ticks (or more, if block orientation requires longer hold).
 * <p>
 * With {@code CONTINUOUS_VISIBLE} player view is rotated, so client and server rotation are the same. With
 * {@code CONTINUOUS_SILENT} only server rotation changes, every step starts from rotation sent in the previous tick,
 * and when there is nothing to do it returns to client rotation with the same speed, plus whatever the player rotated
 * this tick, so the player's own rotation is never slowed down.
 */
@NullMarked
public class ContinuousItemUseCalculator extends ItemUseCalculator {

    private final HitAreaAimCalculator aimCalculator;
    private final boolean visible;
    private final double maxXRotStep;
    private final double maxYRotStep;
    private @Nullable Rotation previousClient;

    public ContinuousItemUseCalculator(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, @Nullable ItemUsePositions positions, InteractionConfig config) {
        super(level, gameMode, player, provider, positions, config);
        this.aimCalculator = new HitAreaAimCalculator(level, config);
        this.visible = config.aimMode() == AimMode.CONTINUOUS_VISIBLE;
        this.maxXRotStep = config.xRotSpeed() / 20;
        this.maxYRotStep = config.yRotSpeed() / 20;
    }

    @Override
    public void tick(boolean allowAction) {
        super.tick(allowAction);
        // after super.tick, so onNoTarget sees client rotation from the previous tick
        previousClient = new Rotation(player.getXRot(), player.getYHeadRot());
    }

    @Override
    protected ItemUseAim aim(ItemUseTarget target, Rotation server, Rotation client) {
        return aim(aimCalculator, player, player.getEyePosition(), target, server, client, maxXRotStep, maxYRotStep);
    }

    /**
     * One rotation step towards the target
     * @param from rotation the step starts from
     * @param client limits are relative to it
     * @return {@link ItemUseAim.OnTarget} when rotation after the step is on target, even if it is not the rotation
     * search aims at; {@link ItemUseAim.Aiming} otherwise
     */
    public static ItemUseAim aim(
            HitAreaAimCalculator aimCalculator,
            Entity exclude,
            Vec3 eye,
            ItemUseTarget target,
            Rotation from,
            Rotation client,
            double maxXRotStep,
            double maxYRotStep
    ) {
        HitAreaAimCalculator.Aim aim = aimCalculator.search(exclude, eye, target, from, client);
        if (aim == null) {
            return ItemUseAim.IMPOSSIBLE;
        }

        Rotation next = RotationStep.step(from, aim.rotation(), maxXRotStep, maxYRotStep);
        if (next.equals(aim.rotation())) {
            return new ItemUseAim.OnTarget(next, aim.hit());
        }

        // rotation can be on target before reaching searched rotation, for example when crossing face edge
        BlockHitResult hit = aimCalculator.check(exclude, eye, target, next, client);
        return hit != null ? new ItemUseAim.OnTarget(next, hit) : new ItemUseAim.Aiming(next);
    }

    @Override
    protected Rotation getServerRotation(Rotation client) {
        // view is rotated, there is only one rotation
        return visible ? client : super.getServerRotation(client);
    }

    @Override
    protected @Nullable Rotation onNoTarget(Rotation server, Rotation client) {
        if (visible) {
            return null;
        }

        Rotation next = previousClient != null
                // returning to client rotation shouldn't limit how fast the player rotates
                ? RotationStep.follow(server, client, previousClient, maxXRotStep, maxYRotStep)
                : RotationStep.step(server, client, maxXRotStep, maxYRotStep);
        next = RotationStep.sameTurn(next, client);

        // vanilla sends client rotation without our help
        return next.equals(client) ? null : next;
    }

    @Override
    protected void afterClaim(Rotation rotation, Rotation client) {
        // view changes only after successful claim, otherwise camera would turn towards target we don't use
        if (!visible || rotation.equals(client)) {
            return;
        }

        // old rotation values are not touched, so rendering interpolates to new rotation during the next tick,
        // while mouse movements are applied on top of it;
        // aim rotations are already within xRot range, step between them stays within it
        FakeRotation.INSTANCE.interpolateView();
        player.setXRot(rotation.xRot());
        player.setYRot(rotation.yRot());
        player.setYHeadRot(rotation.yRot());
    }

    @Override
    protected int getRequiredTicks(ItemUseTarget target) {
        // both count the same previous ticks on target
        return Math.max(super.getRequiredTicks(target), config.requiredTicksOnTarget());
    }
}