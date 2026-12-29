package com.zergatul.cheatutils.mixins.neoforge;

import com.zergatul.cheatutils.modules.esp.FreeCam;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ScreenEffectRenderer.class)
public abstract class MixinScreenEffectRenderer {

    @Inject(method = "getViewBlockingStateAndPos", at = @At("HEAD"), cancellable = true)
    private static void onCheckBlockOverlay(CallbackInfoReturnable<?> info) {
        if (FreeCam.INSTANCE.isActive()) {
            info.cancel();
        }
    }
}
