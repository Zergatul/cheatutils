package com.zergatul.cheatutils.gametest.mixins;

import com.mojang.blaze3d.platform.Window;
import com.zergatul.cheatutils.gametest.framework.GameLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** User can continue working while tests are running: switch to another window or minimize the game. */
@Mixin(Window.class)
public abstract class MixinWindow {

    // Minecraft is active until this event.
    @Inject(method = "onFocus", at = @At("HEAD"), cancellable = true)
    private void onFocusChanged(CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = { "onResize", "onFramebufferResize", "onIconify" }, at = @At("HEAD"), cancellable = true)
    private void onWindowEvent(CallbackInfo info) {
        if (GameLoop.isActive()) {
            info.cancel();
        }
    }
}