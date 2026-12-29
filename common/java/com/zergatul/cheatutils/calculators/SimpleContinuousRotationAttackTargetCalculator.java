package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class SimpleContinuousRotationAttackTargetCalculator extends ContinuousRotationAttackTargetCalculator {

    public SimpleContinuousRotationAttackTargetCalculator(
            Level level,
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            PriorityFunction priorityFunction,
            EntityFilter entityFilter,
            InteractionConfig config,
            EntityAction action
    ) {
        super(level, gameMode, player, priorityFunction, entityFilter, config, action);
    }

    @Override
    protected @Nullable Rotation aim(Vec3 eyePosition, Rotation from, Rotation center, Entity entity, double maxReach, @Nullable RotationLimits limits) {
        // DeltaRotationCalculator aims at edges, so we deflate BB a bit
        return DeltaRotationCalculator.calculate(eyePosition, from, DeltaRotationCalculator.inset(entity.getBoundingBox()), center, limits);
    }

    @Override
    protected boolean picks(Vec3 eyePosition, Rotation rotation, Entity entity, double maxReach) {
        return DeltaRotationCalculator.hits(eyePosition, rotation, entity.getBoundingBox());
    }
}