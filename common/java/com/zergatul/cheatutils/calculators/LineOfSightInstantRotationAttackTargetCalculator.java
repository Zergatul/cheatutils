package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Future;

public class LineOfSightInstantRotationAttackTargetCalculator extends AttackTargetCalculator {

    private final Level level;
    private final MultiPlayerGameMode gameMode;
    private final LocalPlayer player;
    private final PriorityFunction priorityFunction;
    private final EntityFilter entityFilter;
    private final InteractionConfig config;

    public LineOfSightInstantRotationAttackTargetCalculator(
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
        Rotation current = new Rotation(player.getXRot(), player.getYHeadRot());
        AttackRange attackRange = getAttackRange(player, config);
        double maxReach = attackRange.maxReach();
        double maxReachSqr = maxReach * maxReach;

        // cheap checks first, line of sight search is done only for candidates in priority order
        List<Candidate> candidates = new ArrayList<>();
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
        }

        candidates.sort(Comparator
                .comparingInt(Candidate::priority)
                .thenComparingDouble(Candidate::distanceSqr));

        LineOfSightRotationCalculator lineOfSight = new LineOfSightRotationCalculator(level);
        LineOfSightRotationCalculator.Limits limits = config.limitDeltaRotation()
                ? new LineOfSightRotationCalculator.Limits(config.xRotDelta(), config.yRotDelta())
                : null;
        for (Candidate candidate : candidates) {
            // user filter goes before line of sight search, so rejected entities don't cost ray casts
            if (!entityFilter.matches(candidate.entity())) {
                continue;
            }

            Rotation delta = lineOfSight.calculate(player, eyePosition, current, candidate.entity(), maxReach, limits);
            if (delta != null) {
                return createRotateAndAttackFuture(gameMode, player, candidate.entity(), current, delta);
            }
        }

        return null;
    }

    private record Candidate(Entity entity, int priority, double distanceSqr) {}
}