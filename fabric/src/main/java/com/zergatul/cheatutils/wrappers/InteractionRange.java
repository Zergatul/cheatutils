package com.zergatul.cheatutils.wrappers;

import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.modules.hacks.Reach;
import net.minecraft.world.entity.player.Player;

/**
 * 1.20.1: there are no vanilla attributes for interaction range, values are from MultiPlayerGameMode.getPickRange and GameRenderer.pick
 */
public class InteractionRange {

    public static double getBlock(Player player) {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideReachDistance()) {
            return config.reachDistance();
        }
        return player.isCreative() ? 5 : 4.5;
    }

    public static double getEntity(Player player) {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideAttackRange()) {
            return config.attackRange();
        }
        return player.isCreative() ? 6 : 3;
    }
}