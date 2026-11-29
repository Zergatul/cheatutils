package com.zergatul.cheatutils.calculators;

import net.minecraft.world.entity.Entity;

@FunctionalInterface
public interface EntityFilter {
    boolean matches(Entity entity);
}