package com.zergatul.cheatutils.mixins.forge;

import com.mojang.authlib.GameProfile;
import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.modules.hacks.Reach;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayer extends AbstractClientPlayer {

    public MixinLocalPlayer(ClientLevel level, GameProfile profile) {
        super(level, profile);
    }

    // methods from IForgePlayer
    @Override
    public double getBlockReach() {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        return config.overrideReachDistance() ? config.reachDistance() : super.getBlockReach();
    }

    @Override
    public double getEntityReach() {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        return config.overrideAttackRange() ? config.attackRange() : super.getEntityReach();
    }
}