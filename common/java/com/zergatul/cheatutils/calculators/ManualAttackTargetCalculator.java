package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.controllers.FakeRotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Iterator;
import java.util.concurrent.Future;

/** Player rotates as usual, attack happens when player looks at the target */
@NullMarked
public class ManualAttackTargetCalculator extends AttackTargetCalculator {

    private final Level level;
    private final MultiPlayerGameMode gameMode;
    private final LocalPlayer player;
    private final PriorityFunction priorityFunction;
    private final EntityFilter entityFilter;
    private final InteractionConfig config;
    private final TicksOnTarget ticksOnTarget = new TicksOnTarget();
    /** Target under crosshair in the last tick */
    private @Nullable Entity target;

    public ManualAttackTargetCalculator(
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
        if (!allowAttack && config.requiredTicksOnTarget() == 0) {
            // ticks on target are not used, skip ray cast
            target = null;
            return null;
        }

        // counted even when attack is not allowed, so they accumulate during cooldown
        Entity target = findTarget();
        this.target = target;
        if (target != null && !FakeRotation.INSTANCE.setServerRotation(player.getXRot(), player.getYHeadRot())) {
            // other module sends another rotation in this tick, claiming player rotation keeps it from doing so
            // later in the tick, since attack relies on player rotation
            ticksOnTarget.update(null);
            return null;
        }

        int previousTicksOnTarget = ticksOnTarget.update(target);
        if (!allowAttack || target == null || previousTicksOnTarget < config.requiredTicksOnTarget()) {
            return null;
        }

        return createActionFuture(gameMode, player, target);
    }

    @Override
    public boolean hasTarget() {
        return target != null;
    }

    private @Nullable Entity findTarget() {
        Vec3 eyePosition = player.getEyePosition();
        Vec3 direction = player.calculateViewVector(player.getXRot(), player.getYHeadRot());
        RayCastCalculator rayCasts = new RayCastCalculator(level);

        Iterator<RayCastCalculator.Entry> iterator = rayCasts.calculate(player, eyePosition, direction, getMaxReach(player, config)).iterator();
        if (!iterator.hasNext()) {
            return null;
        }

        // first entry
        RayCastCalculator.Entry entry = iterator.next();
        if (entry instanceof RayCastCalculator.EntityEntry entityEntry) {
            if (isValidTarget(entityEntry.getEntity())) {
                return entityEntry.getEntity();
            }
        }

        if (config.requiresLineOfSight()) {
            return null;
        }

        // we intentionally ignore priorities here and pick the closest target;
        // requiresLineOfSight=false + aimMode=MANUAL is a bit weird anyway
        while (iterator.hasNext()) {
            entry = iterator.next();
            if (entry instanceof RayCastCalculator.EntityEntry entityEntry) {
                if (isValidTarget(entityEntry.getEntity())) {
                    return entityEntry.getEntity();
                }
            }
        }

        return null;
    }

    private boolean isValidTarget(Entity entity) {
        if (entity instanceof LivingEntity living && !living.isAlive()) {
            return false;
        }
        return priorityFunction.calculate(entity) >= 0 && entityFilter.matches(entity);
    }
}