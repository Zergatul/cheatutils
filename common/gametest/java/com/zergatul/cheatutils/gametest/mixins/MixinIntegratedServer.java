package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.ServerGate;
import net.minecraft.CrashReport;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IntegratedServer.class)
public abstract class MixinIntegratedServer {

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void onTickStarted(CallbackInfo info) {
        ServerGate.onTickStarted();
    }

    @Inject(method = "tickServer", at = @At("RETURN"))
    private void onTickFinished(CallbackInfo info) {
        ServerGate.onTickFinished();
    }

    // Fail current test instead of crashing the client.
    @Inject(method = "onServerCrash", at = @At("HEAD"), cancellable = true)
    private void onServerCrash(CrashReport report, CallbackInfo info) {
        ServerGate.onCrash(report);
        info.cancel();
    }
}