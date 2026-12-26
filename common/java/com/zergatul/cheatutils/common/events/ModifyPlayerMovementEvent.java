package com.zergatul.cheatutils.common.events;

import net.minecraft.world.phys.Vec3;

/** Position and ground state reported by LocalPlayer.sendPosition(). */
public class ModifyPlayerMovementEvent {

    public Vec3 position;
    public boolean onGround;

    public ModifyPlayerMovementEvent(Vec3 position, boolean onGround) {
        this.position = position;
        this.onGround = onGround;
    }
}