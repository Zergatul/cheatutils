package com.zergatul.cheatutils.mixins.neoforge;

import com.zergatul.cheatutils.controllers.TpsCounterController;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.ClientboundCustomSetTimePayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.neoforged.neoforge.network.handlers.ClientPayloadHandler")
public abstract class MixinClientPayloadHandler {

    @SuppressWarnings("UnstableApiUsage")
    @Inject(
            method = "handle(Lnet/neoforged/neoforge/network/payload/ClientboundCustomSetTimePayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At("TAIL"))
    private static void onHandleCustomSetTimePayload(ClientboundCustomSetTimePayload payload, IPayloadContext context, CallbackInfo info) {
        TpsCounterController.INSTANCE.processGameTime(payload.gameTime());
    }
}