package com.zergatul.cheatutils.calculators;

import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Counts consecutive ticks when rotation sent to the server hit the same entity. Kill Aura sends attack after rotation
 * of the same tick, so server always has rotation that hits the target when attack arrives. Requiring previous ticks
 * means rotation was on the target for some time before the attack.
 */
@NullMarked
public final class TicksOnTarget {

    private @Nullable Entity entity;
    private int ticks;

    /**
     * Should be called every tick, including ticks when attack is not allowed
     * @param hit entity hit by rotation sent in the current tick, {@code null} if none or unknown
     * @return number of consecutive previous ticks the same entity was hit
     */
    public int update(@Nullable Entity hit) {
        int previous = hit != null && hit == entity ? ticks : 0;
        entity = hit;
        ticks = hit != null ? previous + 1 : 0;
        return previous;
    }
}