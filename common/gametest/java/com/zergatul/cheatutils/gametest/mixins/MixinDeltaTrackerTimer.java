package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.GameLoop;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeltaTracker.Timer.class)
public abstract class MixinDeltaTrackerTimer {

    @Shadow
    private float deltaTicks;

    @Shadow
    private float deltaTickResidual;

    @Inject(method = "advanceGameTime", at = @At("HEAD"), cancellable = true)
    private void onAdvanceGameTime(long currentMs, CallbackInfoReturnable<Integer> info) {
        if (GameLoop.isActive()) {
            deltaTicks = GameLoop.getFrameDeltaTicks();
            deltaTickResidual = GameLoop.getFramePartialTick();
            info.setReturnValue(GameLoop.getFrameTicks());
        }
    }
}