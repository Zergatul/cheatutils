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

public class SimpleAttackTargetCalculator extends AttackTargetCalculator {

    private final Level level;
    private final MultiPlayerGameMode gameMode;
    private final LocalPlayer player;
    private final PriorityFunction priorityFunction;
    private final EntityFilter entityFilter;
    private final InteractionConfig config;

    public SimpleAttackTargetCalculator(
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

            if (config.limitDeltaRotation()) {
                Rotation delta = DeltaRotationCalculator.calculate(eyePosition, direction, boundingBox);
                if (Math.abs(delta.xRot()) > config.xRotDelta()) {
                    continue;
                }
                if (Math.abs(delta.yRot()) > config.yRotDelta()) {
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
        }

        if (bestTarget != null) {
            return createSimpleAttackFuture(gameMode, player, bestTarget);
        } else {
            return null;
        }
    }
}