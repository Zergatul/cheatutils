package com.zergatul.cheatutils.gametest.mixins;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.zergatul.cheatutils.gametest.framework.GameLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class MixinFramerateLimitTracker {

    // Ignores throttling in menus and when there is no input for a long time.
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void onGetFramerateLimit(CallbackInfoReturnable<Integer> info) {
        if (GameLoop.isActive()) {
            info.setReturnValue(260);
        }
    }
}