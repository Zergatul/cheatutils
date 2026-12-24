package com.zergatul.cheatutils.gametest.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zergatul.cheatutils.gametest.framework.ServerGate;
import com.zergatul.cheatutils.gametest.framework.TestClock;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer {

    private static final long IDLE_WAIT_NANOS = 1_000_000;

    @Shadow
    private volatile boolean running;

    @Shadow
    private boolean stopped;

    @Shadow
    private volatile boolean isReady;

    @Shadow
    private long nextTickTimeNanos;

    // The server starts next tick when current time reaches the scheduled time.
    @ModifyExpressionValue(method = "haveTime", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;getNanos()J"))
    private long waitForTickRequest(long now) {
        // Test controls only regular ticks. Starting and stopping servers execute chunk tasks in the time left.
        if (!((Object) this instanceof IntegratedServer) || !isReady || stopped) {
            return now;
        }
        if (!running || ServerGate.isTickRequested()) {
            return Long.MAX_VALUE;
        }
        // Controls how long the thread sleeps. Also prevents "Can't keep up!" after long pauses.
        nextTickTimeNanos = now + IDLE_WAIT_NANOS;
        return Long.MIN_VALUE;
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void onBeforeStop(CallbackInfo info) {
        TestClock.startRealTime();
    }

    @Inject(method = "stopServer", at = @At("RETURN"))
    private void onAfterStop(CallbackInfo info) {
        TestClock.stopRealTime();
    }
}