package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.Future;

public class SearchAttackTargetCalculator extends AttackTargetCalculator {

    public SearchAttackTargetCalculator(Level level, LocalPlayer player, InteractionConfig config) {

    }

    @Override
    public @Nullable Future<Void> calculate() {
        return null;
    }
}