package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.ServerGate;
import com.zergatul.cheatutils.gametest.framework.TestClock;
import net.minecraft.Util;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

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
    @Redirect(method = "haveTime", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;getNanos()J"))
    private long waitForTickRequest() {
        long now = Util.getNanos();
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

    // World icon is read with java.io.File, which cannot point to the in-memory file system. Nobody sees it anyway.
    @Inject(method = "loadStatusIcon", at = @At("HEAD"), cancellable = true)
    private void onLoadStatusIcon(CallbackInfoReturnable<Optional<ServerStatus.Favicon>> info) {
        info.setReturnValue(Optional.empty());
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