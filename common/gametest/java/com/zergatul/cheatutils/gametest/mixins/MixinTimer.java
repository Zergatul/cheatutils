package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.GameLoop;
import net.minecraft.client.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Timer.class)
public abstract class MixinTimer {

    @Shadow
    public float partialTick;

    @Shadow
    public float tickDelta;

    @Inject(method = "advanceTime", at = @At("HEAD"), cancellable = true)
    private void onAdvanceTime(long currentMs, CallbackInfoReturnable<Integer> info) {
        if (GameLoop.isActive()) {
            tickDelta = GameLoop.getFrameDeltaTicks();
            partialTick = GameLoop.getFramePartialTick();
            info.setReturnValue(GameLoop.getFrameTicks());
        }
    }
}