package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.ServerGate;
import com.zergatul.cheatutils.gametest.framework.TestClock;
import net.minecraft.Util;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer {

    private static final long IDLE_WAIT_MS = 1;
    private static final int SPAWN_RADIUS = 3;

    @Shadow
    private volatile boolean running;

    @Shadow
    private boolean stopped;

    @Shadow
    private volatile boolean isReady;

    @Shadow
    private long nextTickTime;

    // The server starts next tick when current time reaches the scheduled time.
    @Redirect(method = "haveTime", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;getMillis()J"))
    private long waitForTickRequest() {
        long now = Util.getMillis();
        // Test controls only regular ticks. Starting and stopping servers execute chunk tasks in the time left.
        if (!((Object) this instanceof IntegratedServer) || !isReady || stopped) {
            return now;
        }
        if (!running || ServerGate.isTickRequested()) {
            return Long.MAX_VALUE;
        }
        // Prevents "Can't keep up!" after long pauses.
        nextTickTime = now + IDLE_WAIT_MS;
        return Long.MIN_VALUE;
    }

    // Vanilla generates 23x23 chunks around the spawn before the player can join. Tests don't need them.
    @ModifyConstant(method = "prepareLevels", constant = @Constant(intValue = 11))
    private int onGetSpawnRadius(int radius) {
        return SPAWN_RADIUS;
    }

    @ModifyConstant(method = "prepareLevels", constant = @Constant(intValue = 441))
    private int onGetSpawnChunkCount(int count) {
        return (2 * SPAWN_RADIUS - 1) * (2 * SPAWN_RADIUS - 1);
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