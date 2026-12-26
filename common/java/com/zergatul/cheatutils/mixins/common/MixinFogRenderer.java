package com.zergatul.cheatutils.mixins.common;

import com.mojang.blaze3d.systems.RenderSystem;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.SetupFogEvent;
import com.zergatul.cheatutils.configs.modules.FogConfig;
import com.zergatul.cheatutils.modules.visuals.Fog;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class MixinFogRenderer {

    @Inject(at = @At("HEAD"), method = "setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V", cancellable = true)
    private static void onSetupFog(Camera livingentity, FogRenderer.FogMode mobeffectinstance, float localplayer, boolean holder, float f, CallbackInfo info) {
        FogConfig config = Fog.INSTANCE.getSettings().get();
        if (config.enabled() && FogConfig.METHOD_SKIP_SETUP_FOG.equals(config.method())) {
            info.cancel();
        }
    }

    @Inject(at = @At("TAIL"), method = "setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V")
    private static void onAfterSetupFog(Camera livingentity, FogRenderer.FogMode mobeffectinstance, float localplayer, boolean holder, float f, CallbackInfo info) {
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        SetupFogEvent event = new SetupFogEvent(start, end);
        Events.SetupFog.trigger(event);
        if (start != event.getFogStart()) {
            RenderSystem.setShaderFogStart(event.getFogStart());
        }
        if (end != event.getFogEnd()) {
            RenderSystem.setShaderFogEnd(event.getFogEnd());
        }
    }

    @ModifyInvocationResult(
            method = "setupColor",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z", ordinal = 0))
    private static boolean onOverrideNightVisionEffect(boolean original) {
        return FullBright.INSTANCE.shouldFakeNighVision() || original;
    }
}