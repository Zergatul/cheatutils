package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.GameLoop;
import com.zergatul.cheatutils.gametest.framework.GameTestRunner;
import com.zergatul.cheatutils.gametest.framework.TestClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    private @Nullable IntegratedServer singleplayerServer;

    @Shadow
    protected abstract void runTick(boolean renderLevel);

    // Tests run inside the main loop instead of one of the frames.
    @Redirect(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
    private void runTests(Minecraft instance, boolean renderLevel) {
        if (!GameTestRunner.tryRun(instance)) {
            runTick(renderLevel);
        }
    }

    // Vanilla waits here until the server stops, but it stops only in the tick when it notices that the player left.
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
    private void onBeforeDisconnect(CallbackInfo info) {
        if (singleplayerServer != null) {
            singleplayerServer.halt(false);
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

    // Ignores throttling in menus.
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void onGetFramerateLimit(CallbackInfoReturnable<Integer> info) {
        if (GameLoop.isActive()) {
            info.setReturnValue(260);
        }
    }
}