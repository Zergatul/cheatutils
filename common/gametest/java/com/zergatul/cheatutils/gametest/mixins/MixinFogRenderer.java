package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.FullBrightGameTest;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class MixinFogRenderer {

    // 1.21.11 uploads the fog color to the GPU without keeping it in the camera render state.
    @Inject(method = "computeFogColor", at = @At("RETURN"))
    private void captureFogColor(CallbackInfoReturnable<Vector4f> info) {
        Vector4f color = info.getReturnValue();
        FullBrightGameTest.maxFogChannel = Math.max(color.x, Math.max(color.y, color.z));
    }
}