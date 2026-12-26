package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.Future;

public class SimpleInstantRotationAttackTargetCalculator extends AttackTargetCalculator {

    private final Level level;
    private final MultiPlayerGameMode gameMode;
    private final LocalPlayer player;
    private final PriorityFunction priorityFunction;
    private final EntityFilter entityFilter;
    private final InteractionConfig config;

    public SimpleInstantRotationAttackTargetCalculator(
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
        if (!allowAttack) {
            return null;
        }

        Vec3 eyePosition = player.getEyePosition();
        Vec3 direction = player.calculateViewVector(player.getXRot(), player.getYHeadRot());
        double maxReach = getMaxReach(player, config);
        double maxReachSqr = maxReach * maxReach;
        RotationLimits limits = RotationLimits.from(config);

        Entity bestTarget = null;
        int bestPriority = Integer.MAX_VALUE;
        double bestDistanceSqr = Double.MAX_VALUE;
        Rotation bestDeltaRotation = null;
        for (Entity entity : getEntities(level)) {
            if (entity instanceof LivingEntity living) {
                if (!living.isAlive()) {
                    continue;
                }
            }

            int priority = priorityFunction.calculate(entity);
            if (priority < 0 || priority > bestPriority) {
                continue;
            }

            AABB boundingBox = entity.getBoundingBox();
            double distanceSqr = boundingBox.distanceToSqr(eyePosition);
            if (distanceSqr > maxReachSqr) {
                continue;
            }

            if (priority == bestPriority && distanceSqr >= bestDistanceSqr) {
                continue;
            }

            // DeltaRotationCalculator aims at edges, so we deflate BB a bit
            Rotation deltaRotation = DeltaRotationCalculator.calculate(eyePosition, direction, DeltaRotationCalculator.inset(boundingBox), limits);
            if (deltaRotation == null) {
                // no rotation within limits
                continue;
            }

            // run user code at the very end, assuming it may be the slowest
            if (!entityFilter.matches(entity)) {
                continue;
            }

            bestTarget = entity;
            bestPriority = priority;
            bestDistanceSqr = distanceSqr;
            bestDeltaRotation = deltaRotation;
        }

        if (bestTarget != null) {
            Rotation current = new Rotation(player.getXRot(), player.getYHeadRot());
            return createRotateAndActionFuture(gameMode, player, bestTarget, current, bestDeltaRotation);
        } else {
            return null;
        }
    }
}