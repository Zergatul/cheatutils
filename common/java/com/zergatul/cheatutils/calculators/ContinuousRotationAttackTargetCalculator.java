package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.utils.MathUtils;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Future;

/**
 * Rotates towards the target with limited speed every tick, and attacks when rotation sent to the server hits the
 * target. With {@code CONTINUOUS_VISIBLE} player view is rotated, see {@link #tickVisible}. With
 * {@code CONTINUOUS_SILENT} only server side rotation is changed, described below.
 * <p>
 * Two rotations are involved:
 * <ul>
 *     <li>client rotation - what player sees; limits are relative to it, so they describe allowed directions around
 *     the crosshair;</li>
 *     <li>server rotation - rotation sent in the previous tick; every step starts from it, so it changes
 *     continuously.</li>
 * </ul>
 * Target is remembered between ticks, and is replaced only when it becomes invalid, or when valid target with better
 * priority appears. When there is no target, server rotation returns to client rotation with the same speed, plus
 * whatever the player rotated this tick, so the player's own rotation is never slowed down.
 */
@NullMarked
public abstract class ContinuousRotationAttackTargetCalculator extends AttackTargetCalculator {

    protected final Level level;
    protected final MultiPlayerGameMode gameMode;
    protected final LocalPlayer player;
    protected final PriorityFunction priorityFunction;
    protected final EntityFilter entityFilter;
    protected final InteractionConfig config;

    private final TicksOnTarget ticksOnTarget = new TicksOnTarget();
    private @Nullable Entity target;
    private @Nullable Rotation previousClient;
    /** Rotation returning to client rotation in this tick, sent by {@link #returnToClient()} */
    private @Nullable Rotation pendingReturn;

    protected ContinuousRotationAttackTargetCalculator(
            Level level,
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            PriorityFunction priorityFunction,
            EntityFilter entityFilter,
            InteractionConfig config,
            EntityAction action
    ) {
        super(action);
        this.level = level;
        this.gameMode = gameMode;
        this.player = player;
        this.priorityFunction = priorityFunction;
        this.entityFilter = entityFilter;
        this.config = config;
    }

    @Override
    public @Nullable Future<Entity> tick(boolean allowAttack) {
        pendingReturn = null;
        if (config.aimMode() == AimMode.CONTINUOUS_VISIBLE) {
            return tickVisible(allowAttack);
        } else {
            return tickSilent(allowAttack);
        }
    }

    @Override
    public boolean hasTarget() {
        return target != null;
    }

    @Override
    public void returnToClient() {
        Rotation rotation = pendingReturn;
        pendingReturn = null;
        if (rotation != null) {
            FakeRotation.INSTANCE.setServerRotation(rotation);
        }
    }

    /**
     * Rotates player view, so there is only one rotation. Limits are relative to current view, so once target is
     * selected, it stays selected while view follows it. Player can break this by rotating away faster than module
     * rotates towards the target.
     */
    private @Nullable Future<Entity> tickVisible(boolean allowAttack) {
        Vec3 eyePosition = player.getEyePosition();
        Rotation client = new Rotation(player.getXRot(), player.getYHeadRot());
        double maxReach = getMaxReach(player, config);
        RotationLimits limits = RotationLimits.from(config);

        Aim aim = selectTarget(eyePosition, client, client, maxReach, limits);
        target = aim != null ? aim.entity() : null;
        if (aim == null) {
            ticksOnTarget.update(null);
            return null;
        }

        Rotation next = RotationStep.step(client, client.add(aim.delta()), config.xRotSpeed() / 20, config.yRotSpeed() / 20);
        next = new Rotation(MathUtils.clamp(next.xRot(), -90, 90), next.yRot());

        // claim rotation for this tick, so other modules don't replace rotation the attack relies on
        if (!FakeRotation.INSTANCE.setServerRotation(next)) {
            // view changes only after successful claim, otherwise camera would turn towards target we don't attack
            ticksOnTarget.update(null);
            return null;
        }

        if (!next.equals(client)) {
            // old rotation values are not touched, so rendering interpolates to new rotation during the next tick,
            // while mouse movements are applied on top of it
            player.setXRot(next.xRot());
            player.setYRot(next.yRot());
            player.setYHeadRot(next.yRot());
        }

        return readyToAttack(allowAttack, eyePosition, next, aim.entity(), maxReach)
                ? createActionFuture(gameMode, player, aim.entity())
                : null;
    }

    private @Nullable Future<Entity> tickSilent(boolean allowAttack) {
        Vec3 eyePosition = player.getEyePosition();
        Rotation client = new Rotation(player.getXRot(), player.getYHeadRot());
        Rotation lastSent = FakeRotation.INSTANCE.getLastSentRotation();
        Rotation server = RotationStep.sameTurn(lastSent != null ? lastSent : client, client);
        double maxReach = getMaxReach(player, config);
        RotationLimits limits = RotationLimits.from(config);

        Aim aim = selectTarget(eyePosition, server, client, maxReach, limits);
        target = aim != null ? aim.entity() : null;

        double maxXRotStep = config.xRotSpeed() / 20;
        double maxYRotStep = config.yRotSpeed() / 20;
        Rotation previous = previousClient;
        previousClient = client;
        Rotation next;
        if (aim != null) {
            // aiming uses exactly configured speed
            next = RotationStep.step(server, server.add(aim.delta()), maxXRotStep, maxYRotStep);
        } else if (previous != null) {
            // returning to client rotation shouldn't limit how fast the player rotates
            next = RotationStep.follow(server, client, previous, maxXRotStep, maxYRotStep);
        } else {
            next = RotationStep.step(server, client, maxXRotStep, maxYRotStep);
        }
        next = RotationStep.sameTurn(next, client);

        if (aim == null && !returnsWhenIdle) {
            // module sends it after other calculators had a chance to claim rotation
            pendingReturn = next.equals(client) ? null : next;
            ticksOnTarget.update(null);
            return null;
        }

        // when there is no target and next rotation is client rotation, vanilla sends it without our help;
        // with target rotation is claimed even if it equals client rotation, because attack relies on it
        boolean claim = aim != null || !next.equals(client);
        if (claim && !FakeRotation.INSTANCE.setServerRotation(next)) {
            // other module owns rotation in this tick, next tick starts from what was actually sent
            ticksOnTarget.update(null);
            return null;
        }

        if (aim == null) {
            ticksOnTarget.update(null);
            return null;
        }

        if (!readyToAttack(allowAttack, eyePosition, next, aim.entity(), maxReach)) {
            return null;
        }

        // server rotation can hit the target while being outside limits, for example after mouse flick
        if (limits != null && !limits.contains(RotationStep.delta(client, next))) {
            return null;
        }

        return createActionFuture(gameMode, player, aim.entity());
    }

    /**
     * Updates ticks on target with rotation sent in this tick. Ticks are counted even when attack is not allowed, so
     * they accumulate during cooldown.
     */
    private boolean readyToAttack(boolean allowAttack, Vec3 eyePosition, Rotation sent, Entity entity, double maxReach) {
        if (!allowAttack && config.requiredTicksOnTarget() == 0) {
            // ticks on target are not used, skip ray cast
            return false;
        }

        boolean hits = picks(eyePosition, sent, entity, maxReach);
        int previousTicksOnTarget = ticksOnTarget.update(hits ? entity : null);
        return allowAttack && hits && previousTicksOnTarget >= config.requiredTicksOnTarget();
    }

    /**
     * @param from rotation the delta is measured from, server rotation
     * @param center rotation the limits are relative to, client rotation
     * @return rotation delta from {@code from} to the closest rotation within limits that hits the entity;
     * {@code null} if there is no such rotation
     */
    protected abstract @Nullable Rotation aim(Vec3 eyePosition, Rotation from, Rotation center, Entity entity, double maxReach, @Nullable RotationLimits limits);

    /** Checks if look ray with {@code rotation} hits the entity, so attack is allowed */
    protected abstract boolean picks(Vec3 eyePosition, Rotation rotation, Entity entity, double maxReach);

    private @Nullable Aim selectTarget(Vec3 eyePosition, Rotation server, Rotation client, double maxReach, @Nullable RotationLimits limits) {
        double maxReachSqr = maxReach * maxReach;

        // cheap checks first
        List<Candidate> candidates = new ArrayList<>();
        int rememberedPriority = -1;
        for (Entity entity : getEntities(level)) {
            if (entity instanceof LivingEntity living) {
                if (!living.isAlive()) {
                    continue;
                }
            }

            int priority = priorityFunction.calculate(entity);
            if (priority < 0) {
                continue;
            }

            double distanceSqr = entity.getBoundingBox().distanceToSqr(eyePosition);
            if (distanceSqr > maxReachSqr) {
                continue;
            }

            candidates.add(new Candidate(entity, priority, distanceSqr));
            if (entity == target) {
                rememberedPriority = priority;
            }
        }

        candidates.sort(Comparator
                .comparingInt(Candidate::priority)
                .thenComparingDouble(Candidate::distanceSqr));

        // remembered target is checked right after candidates with better priority
        boolean rememberedChecked = rememberedPriority < 0;
        for (Candidate candidate : candidates) {
            if (!rememberedChecked && candidate.priority() >= rememberedPriority) {
                rememberedChecked = true;
                assert target != null;
                Aim aim = tryAim(eyePosition, server, client, target, maxReach, limits);
                if (aim != null) {
                    return aim;
                }
            }

            if (candidate.entity() == target) {
                continue;
            }

            Aim aim = tryAim(eyePosition, server, client, candidate.entity(), maxReach, limits);
            if (aim != null) {
                return aim;
            }
        }

        return null;
    }

    private @Nullable Aim tryAim(Vec3 eyePosition, Rotation server, Rotation client, Entity entity, double maxReach, @Nullable RotationLimits limits) {
        // user filter goes first, so rejected entities don't cost aim calculations
        if (!entityFilter.matches(entity)) {
            return null;
        }

        Rotation delta = aim(eyePosition, server, client, entity, maxReach, limits);
        return delta != null ? new Aim(entity, delta) : null;
    }

    private record Candidate(Entity entity, int priority, double distanceSqr) {}

    private record Aim(Entity entity, Rotation delta) {}
}