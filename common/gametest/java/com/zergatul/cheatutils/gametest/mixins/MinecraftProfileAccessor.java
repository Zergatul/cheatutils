package com.zergatul.cheatutils.gametest.mixins;

import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public interface MinecraftProfileAccessor {

    @Accessor("profileFuture")
    CompletableFuture<ProfileResult> getProfileFuture_Test();

    @Mutable
    @Accessor("profileFuture")
    void setProfileFuture_Test(CompletableFuture<ProfileResult> profileFuture);
}