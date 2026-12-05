package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.*;
import com.zergatul.cheatutils.concurrent.AfterSendPlayerPosExecutor;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.utils.NearbyBlockEnumerator;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Item use counterpart of {@link AttackTargetCalculator}. Base class owns the loop shared by all aim modes:
 * scan positions, keep working on selected position until done, count ticks on target, action interval,
 * item preparation. Subclasses only decide which rotation to send.
 * <p>
 * Only one rotation can be sent per tick, so calculator works on one position at a time and uses item at most once
 * per tick. Position which needs preparation (rotation hold, continuous aiming) blocks other positions until it is
 * done or no longer valid.
 */
@NullMarked
public abstract class ItemUseCalculator {

    protected final Level level;
    protected final MultiPlayerGameMode gameMode;
    protected final LocalPlayer player;
    protected final ItemUseRequestProvider provider;
    protected final InteractionConfig config;
    protected final ItemUsePlanner planner;
    private final ItemSelector itemSelector = new ItemSelector();
    private final ActionInterval interval;
    private final ItemUseTicksOnTarget ticksOnTarget = new ItemUseTicksOnTarget();
    private @Nullable BlockPos current;

    protected ItemUseCalculator(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, InteractionConfig config) {
        this.level = level;
        this.gameMode = gameMode;
        this.player = player;
        this.provider = provider;
        this.config = config;
        this.planner = new ItemUsePlanner(level, player, config);
        this.interval = new ActionInterval(config.actionIntervalTicks());
    }

    public static ItemUseCalculator create(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, InteractionConfig config) {
        return switch (config.aimMode()) {
            case NONE -> new NoneItemUseCalculator(level, gameMode, player, provider, config);
            case INSTANT -> new InstantItemUseCalculator(level, gameMode, player, provider, config);
            case CONTINUOUS_SILENT, CONTINUOUS_VISIBLE -> new ContinuousItemUseCalculator(level, gameMode, player, provider, config);
            case MANUAL -> new ManualItemUseCalculator(level, gameMode, player, provider, config);
        };
    }

    /**
     * Called every tick after player aiStep while module is active
     * @param allowAction {@code false} when module doesn't allow item use in this tick; rotation still updates
     */
    public void tick(boolean allowAction) {
        boolean actionReady = interval.begin() && allowAction;

        Rotation client = new Rotation(player.getXRot(), player.getYHeadRot());
        Rotation server = getServerRotation(client);

        Selection selection = select(server, client);
        if (selection == null) {
            current = null;
            ticksOnTarget.update(null);
            Rotation rotation = onNoTarget(server, client);
            if (rotation != null && FakeRotation.INSTANCE.setServerRotation(rotation)) {
                afterClaim(rotation, client);
            }
            interval.end(false);
            return;
        }

        current = selection.pos();
        ItemUseTarget target = selection.target();
        ItemUseAim.OnTarget onTarget = selection.aim() instanceof ItemUseAim.OnTarget found ? found : null;
        Rotation rotation = switch (selection.aim()) {
            case ItemUseAim.Aiming aiming -> aiming.rotation();
            // block orientation depends on rotation server has when item use arrives,
            // so reserve client rotation too, otherwise another module can change it in this tick
            case ItemUseAim.OnTarget aim -> aim.rotation() == null && target.rotation() != null ? client : aim.rotation();
            case ItemUseAim.Impossible _ -> throw new IllegalStateException("Impossible targets are not selected");
        };

        if (rotation != null) {
            if (!FakeRotation.INSTANCE.setServerRotation(rotation)) {
                // another module owns rotation in this tick, keep position and try again in the next tick
                ticksOnTarget.update(null);
                interval.end(false);
                return;
            }
            afterClaim(rotation, client);
        }

        int previous = ticksOnTarget.update(onTarget != null ? target : null);
        boolean used = actionReady && onTarget != null && previous >= getRequiredTicks(target);
        if (used) {
            use(selection.request().item(), onTarget.hit());
            current = null;
        }

        interval.end(used);
    }

    /**
     * Must not have side effects, it is also used to check if target can be used right away
     * @param server rotation from {@link #getServerRotation}
     * @param client current client rotation
     */
    protected abstract ItemUseAim aim(ItemUseTarget target, Rotation server, Rotation client);

    /**
     * Rotation server received in the previous tick, aim modes change it as little as possible.
     * yRot is moved by full turns close to client yRot, so switching between fake and client rotation doesn't turn
     * server rotation by 360 degrees.
     */
    protected Rotation getServerRotation(Rotation client) {
        Rotation lastSent = FakeRotation.INSTANCE.getLastSentRotation();
        return RotationStep.sameTurn(lastSent != null ? lastSent : client, client);
    }

    /**
     * Rotation to send in ticks when there is nothing to do
     * @return {@code null} to not claim rotation
     */
    protected @Nullable Rotation onNoTarget(Rotation server, Rotation client) {
        return null;
    }

    /** Called after calculator successfully claimed server rotation for this tick, visible mode rotates player view here */
    protected void afterClaim(Rotation rotation, Rotation client) {}

    /** Ticks with rotation on target required before use */
    protected int getRequiredTicks(ItemUseTarget target) {
        return target.requiredHoldTicks();
    }

    private @Nullable Selection select(Rotation server, Rotation client) {
        // keep working on current position while it is still valid
        if (current != null) {
            Selection selection = evaluate(current, server, client);
            if (selection != null) {
                return selection;
            }
        }

        // prefer positions which can be used right away, otherwise start preparing nearest one
        Selection first = null;
        for (BlockPos pos : NearbyBlockEnumerator.getPositions(player.getEyePosition(), planner.getScanRange())) {
            Selection selection = evaluate(pos, server, client);
            if (selection == null) {
                continue;
            }
            if (isReady(selection)) {
                return selection;
            }
            if (first == null) {
                first = selection;
            }
        }

        return first;
    }

    private @Nullable Selection evaluate(BlockPos pos, Rotation server, Rotation client) {
        ItemUseRequest request = provider.get(pos);
        if (request == null) {
            return null;
        }

        if (!itemSelector.isAvailable(player, request.item(), config.inventoryTransferSlots())) {
            return null;
        }

        // prefer target which can be used right away, otherwise first feasible in planner order
        Selection feasible = null;
        for (ItemUseTarget target : planner.plan(pos, request)) {
            ItemUseAim aim = aim(target, server, client);
            if (aim instanceof ItemUseAim.Impossible) {
                continue;
            }

            Selection selection = new Selection(pos, request, target, aim);
            if (isReady(selection)) {
                return selection;
            }
            if (feasible == null) {
                feasible = selection;
            }
        }

        return feasible;
    }

    private boolean isReady(Selection selection) {
        return selection.aim() instanceof ItemUseAim.OnTarget && getRequiredTicks(selection.target()) == 0;
    }

    private void use(ItemSource source, BlockHitResult hit) {
        // item use goes after rotation packet, same as Kill Aura attack
        AfterSendPlayerPosExecutor.INSTANCE.execute(() -> {
            // item is prepared right before use, so queued uses can't change selected slot for each other
            InteractionHand hand = itemSelector.prepare(player, source, config.inventoryTransferSlots());
            if (hand == null) {
                return;
            }

            InteractionResult result = gameMode.useItemOn(player, hand, hit);
            if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                player.swing(hand, player.getItemInHand(hand).getInteractAnimation(), false);
            }
        });
    }

    private record Selection(BlockPos pos, ItemUseRequest request, ItemUseTarget target, ItemUseAim aim) {}
}