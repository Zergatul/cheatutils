package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.GetFieldOfViewEvent;
import com.zergatul.cheatutils.configs.modules.BobHurtConfig;
import com.zergatul.cheatutils.modules.esp.FreeCam;
import com.zergatul.cheatutils.modules.visuals.BobHurt;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {

    @Inject(at = @At("HEAD"), method = "pick(F)V")
    private void onBeforePick(float vec33, CallbackInfo info) {
        FreeCam.INSTANCE.onBeforeGameRendererPick();
    }

    @Inject(at = @At("TAIL"), method = "pick(F)V")
    private void onAfterPick(float vec33, CallbackInfo info) {
        FreeCam.INSTANCE.onAfterGameRendererPick();
    }

    @Redirect(
            method = "renderItemInHand",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z", ordinal = 0))
    private boolean onRenderItemInHandIsFirstPerson(CameraType cameraType) {
        return FreeCam.INSTANCE.onRenderItemInHandIsFirstPerson(cameraType);
    }

    @Inject(method = "extract", at = @At("HEAD"))
    private void onBeforeExtract(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        Events.RenderStateExtractStart.trigger();
    }

    @Inject(
            at = @At(value = "RETURN", ordinal = 1),
            method = "getFov",
            cancellable = true)
    private void onGetFov(Camera camera, float partialTicks, boolean p_109144_, CallbackInfoReturnable<Float> info) {
        double fov = info.getReturnValue();
        GetFieldOfViewEvent event = new GetFieldOfViewEvent();
        event.set(fov);
        Events.GetFieldOfView.trigger(event);
        if (fov != event.get()) {
            info.setReturnValue((float) event.get());
        }
    }

    @Inject(at = @At("HEAD"), method = "render")
    private void onBeforeRender(DeltaTracker delta, boolean p_109096_, CallbackInfo info) {
        Events.RenderTickStart.trigger(delta);
    }

    @ModifyExpressionValue(
            method = "renderLevel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z", ordinal = 0))
    private boolean onModifyIsFirstPerson3dCrosshair(boolean isFirstPerson) {
        // maybe need priority=2000 like in another call site
        return FreeCam.INSTANCE.onRenderCrosshairIsFirstPerson(isFirstPerson);
    }

    @Inject(at = @At("HEAD"), method = "bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V", cancellable = true)
    private void onBobHurt(PoseStack poseStack, float partialTicks, CallbackInfo info) {
        BobHurtConfig config = BobHurt.INSTANCE.getSettings().get();
        if (config.enabled()) {
            info.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "getNightVisionScale", cancellable = true)
    private static void onBeforeNightVisionScale(LivingEntity camera, float a, CallbackInfoReturnable<Float> info) {
        if (FullBright.INSTANCE.shouldFakeNighVision()) {
            info.setReturnValue(1f);
        }
    }
}