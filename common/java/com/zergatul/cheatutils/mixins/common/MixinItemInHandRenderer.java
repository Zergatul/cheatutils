package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zergatul.cheatutils.configs.modules.HandsViewConfig;
import com.zergatul.cheatutils.modules.visuals.HandsView;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class MixinItemInHandRenderer {

    @Inject(at = @At("HEAD"), method = "renderPlayerArm", cancellable = true)
    private void onBeforeSubmitPlayerArm(
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords,
            float inverseArmHeight,
            float attackValue,
            HumanoidArm arm,
            CallbackInfo info
    ) {
        HandsViewConfig config = HandsView.INSTANCE.getSettings().get();
        if (!config.enabled()) {
            return;
        }
        if (!config.renderArms()) {
            info.cancel();
            return;
        }

        if (arm == HumanoidArm.RIGHT) {
            poseStack.translate(config.armsShift());
        } else {
            poseStack.translate(config.armsShift().multiply(-1, 1, 1));
        }

        poseStack.scale(
                (float) config.armsScale().x,
                (float) config.armsScale().y,
                (float) config.armsScale().z);
    }

    @WrapWithCondition(
            method = "renderArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"),
            require = 2)
    private boolean onBeforeRenderItem(
            ItemInHandRenderer renderer,
            LivingEntity entity,
            ItemStack itemStack,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords
    ) {
        HandsViewConfig config = HandsView.INSTANCE.getSettings().get();
        if (!config.enabled()) {
            return true;
        }
        if (!config.renderItems()) {
            return false;
        }

        // obfuscated method reuses arm local slot, both calls pass right hand context for the right arm
        if (displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
            poseStack.translate(config.itemsShift());
        } else {
            poseStack.translate(config.itemsShift().multiply(-1, 1, 1));
        }

        poseStack.scale(
                (float) config.itemsScale().x,
                (float) config.itemsScale().y,
                (float) config.itemsScale().z);

        return true;
    }
}