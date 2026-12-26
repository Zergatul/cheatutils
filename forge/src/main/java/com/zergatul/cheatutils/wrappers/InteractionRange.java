package com.zergatul.cheatutils.wrappers;

import net.minecraft.world.entity.player.Player;

/** Forge adds attributes for interaction range, Reach settings are applied in MixinLocalPlayer. */
public class InteractionRange {

    public static double getBlock(Player player) {
        return player.getBlockReach();
    }

    public static double getEntity(Player player) {
        return player.getEntityReach();
    }
}