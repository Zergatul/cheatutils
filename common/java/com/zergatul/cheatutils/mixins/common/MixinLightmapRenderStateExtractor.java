package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import com.zergatul.cheatutils.modules.PanicModeState;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class MixinLightmapRenderStateExtractor {

    @ModifyExpressionValue(
            method = "extract",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z", ordinal = 0))
    private boolean onOverrideNightVisionEffect(boolean original) {
        return (!PanicModeState.isActive() && FullBright.INSTANCE.shouldFakeNighVision()) || original;
    }
}