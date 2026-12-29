package com.zergatul.cheatutils.common.events;

import net.minecraft.world.entity.Entity;

public class BeforeAttackEvent implements CancelableEvent {

    private final Entity entity;
    private boolean canceled;

    public BeforeAttackEvent(Entity entity) {
        this.entity = entity;
        this.canceled = false;
    }

    public Entity getEntity() {
        return this.entity;
    }

    @Override
    public void cancel() {
        canceled = true;
    }

    @Override
    public boolean isCanceled() {
        return canceled;
    }
}