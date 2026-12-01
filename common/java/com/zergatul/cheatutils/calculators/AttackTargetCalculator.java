package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.concurrent.AfterSendPlayerPosExecutor;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.utils.FutureHelper;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.Future;

@NullMarked
public abstract class AttackTargetCalculator {

    /**
     * Called every tick after player aiStep while Kill Aura is enabled. Calculators with continuous rotation update
     * rotation every tick, others do nothing when attack is not allowed.
     * @param allowAttack {@code false} when attack is not possible in this tick, for example because of cooldown
     * @return attack future, always {@code null} when {@code allowAttack} is {@code false}
     */
    public abstract @Nullable Future<Void> tick(boolean allowAttack);

    public static AttackTargetCalculator create(
            Level level, MultiPlayerGameMode gameMode, LocalPlayer player,
            PriorityFunction priorityFunction,
            EntityFilter entityFilter,
            InteractionConfig config
    ) {
        return switch (config.aimMode()) {
            case NONE -> new SimpleAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config);
            case INSTANT -> {
                if (config.requiresLineOfSight()) {
                    yield new LineOfSightInstantRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config);
                } else {
                    yield new SimpleInstantRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config);
                }
            }
            // TODO: CONTINUOUS_VISIBLE is not implemented yet, it works the same as CONTINUOUS_SILENT
            case CONTINUOUS_SILENT, CONTINUOUS_VISIBLE -> {
                if (config.requiresLineOfSight()) {
                    yield new LineOfSightContinuousRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config);
                } else {
                    yield new SimpleContinuousRotationAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config);
                }
            }
            case MANUAL -> new ManualAttackTargetCalculator(level, gameMode, player, priorityFunction, entityFilter, config);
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

    protected static AttackRange getAttackRange(LocalPlayer player, InteractionConfig config) {
        AttackRange attackRange = player.getActiveItem().get(DataComponents.ATTACK_RANGE);
        if (attackRange == null) {
            attackRange = AttackRange.defaultFor(player);
        }
        return RangeCalculator.withInteractionConfig(attackRange, config);
    }

    protected static Future<Void> createSimpleAttackFuture(MultiPlayerGameMode gameMode, LocalPlayer player, Entity target) {
        Future<?> future = AfterSendPlayerPosExecutor.INSTANCE.submit(() -> {
            gameMode.attack(player, target);
            player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
            player.connection.send(ServerboundPunchPacket.INSTANCE);
        });
        return FutureHelper.asVoidFuture(future);
    }

    /**
     * Attacks with current rotation when {@code delta} is zero, otherwise sets server rotation to
     * {@code current + delta} first. Returns {@code null} if other module already set fake rotation.
     */
    protected static @Nullable Future<Void> createRotateAndAttackFuture(
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            Entity target,
            Rotation current,
            Rotation delta
    ) {
        if (delta.equals(Rotation.ZERO)) {
            return createSimpleAttackFuture(gameMode, player, target);
        }

        if (!FakeRotation.INSTANCE.setServerRotation(current.add(delta))) {
            // other module already set fake rotation
            return null;
        }

        return createSimpleAttackFuture(gameMode, player, target);
    }
}