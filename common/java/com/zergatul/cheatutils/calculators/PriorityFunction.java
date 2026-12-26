package com.zergatul.cheatutils.calculators;

import net.minecraft.world.entity.Entity;

@FunctionalInterface
public interface PriorityFunction {
    int calculate(Entity entity);
}