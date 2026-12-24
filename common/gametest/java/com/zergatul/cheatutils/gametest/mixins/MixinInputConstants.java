package com.zergatul.cheatutils.gametest.mixins;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.zergatul.cheatutils.gametest.framework.TestInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InputConstants.class)
public abstract class MixinInputConstants {

    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void onIsKeyDown(Window window, int key, CallbackInfoReturnable<Boolean> info) {
        info.setReturnValue(TestInput.isKeyDown(key));
    }

    // Do not listen to the real input, and do not steal the cursor from the user.
    @Inject(method = { "setupKeyboardCallbacks", "setupMouseCallbacks", "grabOrReleaseMouse" }, at = @At("HEAD"), cancellable = true)
    private static void onAccessDevices(CallbackInfo info) {
        info.cancel();
    }
}