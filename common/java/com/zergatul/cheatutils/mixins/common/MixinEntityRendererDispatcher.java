package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.helpers.MixinLevelRendererHelper;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import com.zergatul.cheatutils.modules.hacks.HitboxSize;
import com.zergatul.mixin.InvokeReceiver;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRendererDispatcher {

    @ModifyInvocationResult(
            method = "renderHitbox",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;", ordinal = 0))
    private static AABB onModifyRenderedHitbox(AABB original, @InvokeReceiver Entity entity) {
        return HitboxSize.INSTANCE.get(entity, original);
    }

    @ModifyVariable(
            method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), argsOnly = true)
    private MultiBufferSource onRenderModifyBufferSource(MultiBufferSource bufferSource) {
        Entity entity = MixinLevelRendererHelper.current;
        if (entity != null) {
            return EntityEsp.INSTANCE.onRenderEntityModifyBufferSource(entity, bufferSource);
        } else {
            return bufferSource;
        }
    }
}