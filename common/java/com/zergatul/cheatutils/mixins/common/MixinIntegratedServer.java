package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IntegratedServer.class)
public abstract class MixinIntegratedServer {

    // login uses User.getName(), which can be replaced by UserName module
    // server recognizes singleplayer owner by name, so profile name should match
    @ModifyExpressionValue(
            method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getGameProfile()Lcom/mojang/authlib/GameProfile;"))
    private GameProfile onInitModifySingleplayerProfile(GameProfile profile) {
        String name = Minecraft.getInstance().getUser().getName();
        if (profile.name().equals(name)) {
            return profile;
        }
        return new GameProfile(profile.id(), name, profile.properties());
    }
}