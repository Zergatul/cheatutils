package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {

    @Inject(
            method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
            at = @At("HEAD"),
            cancellable = true)
    private void onExtractNamePlates(
            Entity entity,
            EntityRenderState state,
            float partialTicks,
            double nameTagDistance,
            double belowNameDistance,
            CallbackInfo info
    ) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        if (EspGlobal.enabled) {
            for (EntityEspEntry entityConfig : EntityEsp.INSTANCE.getSettings().get().entries()) {
                if (entityConfig.enabled() && entityConfig.drawTitles() && entityConfig.isValidEntity(entity)) {
                    info.cancel();
                    return;
                }
            }
        }
    }
}