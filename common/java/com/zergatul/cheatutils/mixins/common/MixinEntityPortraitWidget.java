package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.esp.FreeCam;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Both survival and creative inventories extract player from here
@Mixin(EntityPortraitWidget.class)
public abstract class MixinEntityPortraitWidget {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("HEAD"))
    private static void onBeforeExtractEntityRenderState(Entity entity, CallbackInfoReturnable<EntityRenderState> info) {
        FreeCam.INSTANCE.onBeforeRenderPlayerInInventory();
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"))
    private static void onAfterExtractEntityRenderState(Entity entity, CallbackInfoReturnable<EntityRenderState> info) {
        FreeCam.INSTANCE.onAfterRenderPlayerInInventory();
    }
}