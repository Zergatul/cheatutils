package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.visuals.FullBright;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightTexture.class)
public abstract class MixinLightTexture {

    @ModifyInvocationResult(
            method = "updateLightTexture",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z", ordinal = 0))
    private static boolean onOverrideNightVisionEffect(boolean original) {
        return FullBright.INSTANCE.shouldFakeNighVision() || original;
    }
}