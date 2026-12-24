package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastComponent.class)
public abstract class MixinToastManager {

    // Keep unlock notifications out of game test screenshots while preserving mod toasts.
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void suppressUnlockToasts(Toast toast, CallbackInfo info) {
        if (toast instanceof AdvancementToast || toast instanceof RecipeToast) {
            info.cancel();
        }
    }
}