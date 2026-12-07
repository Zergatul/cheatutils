package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.concurrent.AfterSendPlayerPosExecutor;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.utils.FutureHelper;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.Future;

/**
 * Selects entity target and performs {@link EntityAction} on it: attack for Kill Aura, interact for Villager Roller
 */
@NullMarked
public abstract class AttackTargetCalculator {

    protected final EntityAction action;

    protected AttackTargetCalculator(EntityAction action) {
        this.action = action;
    }

    /**
     * Called every tick after player aiStep while module is active. Calculators with continuous rotation update
     * rotation every tick, others do nothing when action is not allowed.
     * @param allowAttack {@code false} when action is not possible in this tick, for example because of cooldown
     * @return action future, always {@code null} when {@code allowAttack} is {@code false}
     */
    public abstract @Nullable Future<Void> tick(boolean allowAttack);

    public static AttackTargetCalculator create(
            Level level, MultiPlayerGameMode gameMode, LocalPlayer player,
            PriorityFunction priorityFunction,
            EntityFilter entityFilter,
            InteractionConfig config,
            EntityAction action
    ) {
        return switch (config.aimMode()) {
            case NONE -> new SimpleAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config, action);
            case INSTANT -> {
                if (config.requiresLineOfSight()) {
                    yield new LineOfSightInstantRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config, action);
                } else {
                    yield new SimpleInstantRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config, action);
                }
            }
            case CONTINUOUS_SILENT, CONTINUOUS_VISIBLE -> {
                if (config.requiresLineOfSight()) {
                    yield new LineOfSightContinuousRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config, action);
                } else {
                    yield new SimpleContinuousRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config, action);
                }
            }
            case MANUAL -> new ManualAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config, action);
        };
    }

    protected static Iterable<Entity> getEntities(Level level) {
        if (level instanceof ClientLevel clientLevel) {
            return clientLevel.entitiesForRendering();
        } else {
            // for tests
            return level.getEntities(
                    EntityTypeTest.forClass(Entity.class),
                    new AABB(
                            -1e9, -1e9, -1e9,
                            +1e9, +1e9, +1e9),
                    _ -> true);
        }
    }

    protected double getMaxReach(LocalPlayer player, InteractionConfig config) {
        return action.getMaxReach(player, config);
    }

    protected Future<Void> createActionFuture(MultiPlayerGameMode gameMode, LocalPlayer player, Entity target) {
        Future<?> future = AfterSendPlayerPosExecutor.INSTANCE.submit(() -> action.perform(gameMode, player, target));
        return FutureHelper.asVoidFuture(future);
    }

    /**
     * Sets server rotation to {@code current + delta} and performs action. Rotation is claimed even when {@code delta}
     * is zero, so other modules don't replace rotation the action relies on. Returns {@code null} if other module
     * already set fake rotation.
     */
    protected @Nullable Future<Void> createRotateAndActionFuture(
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            Entity target,
            Rotation current,
            Rotation delta
    ) {
        if (!FakeRotation.INSTANCE.setServerRotation(current.add(delta))) {
            // other module already set fake rotation
            return null;
        }

        return createActionFuture(gameMode, player, target);
    }
}