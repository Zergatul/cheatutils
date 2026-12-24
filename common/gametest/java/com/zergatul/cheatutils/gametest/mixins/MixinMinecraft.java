package com.zergatul.cheatutils.gametest.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zergatul.cheatutils.gametest.framework.GameTestRunner;
import com.zergatul.cheatutils.gametest.framework.TestClock;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    // Tests run inside the main loop instead of one of the frames.
    @WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
    private void runTests(Minecraft instance, boolean advanceGameTime, Operation<Void> original) {
        if (!GameTestRunner.tryRun(instance)) {
            original.call(instance, advanceGameTime);
        }
    }

    @Inject(method = "doWorldLoad", at = @At("HEAD"))
    private void onBeforeWorldLoad(CallbackInfo info) {
        TestClock.startRealTime();
    }

    @Inject(method = "doWorldLoad", at = @At("RETURN"))
    private void onAfterWorldLoad(CallbackInfo info) {
        TestClock.stopRealTime();
    }
}