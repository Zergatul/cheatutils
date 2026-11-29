package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.Future;

public class SimpleInstantRotationAttackTargetCalculator extends AttackTargetCalculator {

    /** Rotations exactly at box edges can miss the box after float rounding */
    private static final double MAX_INSET = 0.015625;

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
            InteractionConfig config
    ) {
        this.level = level;
        this.gameMode = gameMode;
        this.player = player;
        this.priorityFunction = priorityFunction;
        this.entityFilter = entityFilter;
        this.config = config;
    }

    @Override
    public @Nullable Future<Void> calculate() {
        Vec3 eyePosition = player.getEyePosition();
        Vec3 direction = player.getHeadLookAngle();
        AttackRange attackRange = getAttackRange(player, config);
        double maxReachSqr = attackRange.maxReach() * attackRange.maxReach();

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

            Rotation deltaRotation = null;
            if (config.limitDeltaRotation()) {
                // DeltaRotationCalculator aims at edges, so we deflate BB a bit
                // server approximate fast math by lookup tables may still reject valid at exact edge points
                deltaRotation = DeltaRotationCalculator.calculate(eyePosition, direction, inset(boundingBox));
                if (Math.abs(deltaRotation.xRot()) > config.xRotDelta()) {
                    continue;
                }
                if (Math.abs(deltaRotation.yRot()) > config.yRotDelta()) {
                    continue;
                }
            }

            // run user code at the very end, assuming it may be the slowest
            if (!entityFilter.matches(entity)) {
                continue;
            }

            bestTarget = entity;
            bestPriority = priority;
            bestDistanceSqr = distanceSqr;

            if (config.limitDeltaRotation()) {
                bestDeltaRotation = deltaRotation;
            } else {
                bestDeltaRotation = DeltaRotationCalculator.calculate(eyePosition, direction, boundingBox);
            }
        }

        if (bestTarget != null) {
            Rotation current = new Rotation(player.getXRot(), player.getYHeadRot());
            return createRotateAndAttackFuture(gameMode, player, bestTarget, current, bestDeltaRotation);
        } else {
            return null;
        }
    }

    private static AABB inset(AABB bb) {
        return bb.deflate(
                Math.min(MAX_INSET, bb.getXsize() / 4),
                Math.min(MAX_INSET, bb.getYsize() / 4),
                Math.min(MAX_INSET, bb.getZsize() / 4));
    }
}