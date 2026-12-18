package com.zergatul.cheatutils.mixins.common;

import com.mojang.authlib.GameProfile;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IntegratedServer.class)
public abstract class MixinIntegratedServer {

    // login uses User.getName(), which can be replaced by UserName module
    // server recognizes singleplayer owner by name, so profile name should match
    @ModifyInvocationResult(
            method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getGameProfile()Lcom/mojang/authlib/GameProfile;"))
    private static GameProfile onInitModifySingleplayerProfile(GameProfile profile) {
        String name = Minecraft.getInstance().getUser().getName();
        if (profile.getName().equals(name)) {
            return profile;
        }
        GameProfile modified = new GameProfile(profile.getId(), name);
        modified.getProperties().putAll(profile.getProperties());
        return modified;
    }
}