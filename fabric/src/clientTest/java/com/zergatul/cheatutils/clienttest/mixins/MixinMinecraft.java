package com.zergatul.cheatutils.clienttest.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zergatul.mixin.CancellableLiteInject;
import net.minecraft.client.Minecraft;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    private Thread gameThread;

    /**
     * Returns from the constructor right after {@code Minecraft.instance} is set. The event loop and field initializers
     * are already done; options, services, window, graphics, sound, resources and the Fabric client entrypoint are
     * skipped, so the game directory is never touched.
     */
    @CancellableLiteInject(
            method = "<init>",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;instance:Lnet/minecraft/client/Minecraft;",
                    opcode = Opcodes.PUTSTATIC,
                    shift = At.Shift.AFTER))
    private boolean onInit() {
        // the thread that creates the client is the client thread
        gameThread = Thread.currentThread();
        return true;
    }

    // Keep Minecraft.setLevel and its mod mixins, skip the screen, skull services and the missing sound and rendering engines.
    @Inject(method = "updateScreenAndTick", at = @At("HEAD"), cancellable = true)
    private void onUpdateScreenAndTick(CallbackInfo info) {
        info.cancel();
    }

    @ModifyExpressionValue(
            method = "setLevel",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;isLocalServer:Z", opcode = Opcodes.GETFIELD))
    private boolean onSetLevelSkipServices(boolean isLocalServer) {
        return true;
    }

    @Inject(method = "updateLevelInEngines(Lnet/minecraft/client/multiplayer/ClientLevel;)V", at = @At("HEAD"), cancellable = true)
    private void onUpdateLevelInEngines(CallbackInfo info) {
        info.cancel();
    }
}
