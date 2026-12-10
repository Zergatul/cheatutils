package com.zergatul.cheatutils.mixins.common.iris;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zergatul.cheatutils.modules.esp.FreeCam;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import net.irisshaders.iris.pathways.HandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HandRenderer.class)
public abstract class MixinHandRenderer {

    @ModifyExpressionValue(
            method = "canRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean onModifyIsCameraDetached(boolean value) {
        return !PanicModeState.isActive(PanicModeCategory.VISUALS) && FreeCam.INSTANCE.isCameraDetached(value);
    }
}