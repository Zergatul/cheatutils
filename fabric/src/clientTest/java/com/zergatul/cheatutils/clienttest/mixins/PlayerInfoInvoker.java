package com.zergatul.cheatutils.clienttest.mixins;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PlayerInfo.class)
public interface PlayerInfoInvoker {

    @Invoker("setGameMode")
    void setGameMode_Test(GameType gameMode);
}