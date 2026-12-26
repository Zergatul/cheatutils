package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.StatusEffectsConfig;
import com.zergatul.cheatutils.modules.visuals.BetterStatusEffects;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class MixinGui {

    @Inject(at = @At("HEAD"), method = "renderEffects", cancellable = true)
    private void onRenderEffects(GuiGraphics graphics, CallbackInfo info) {
        StatusEffectsConfig config = BetterStatusEffects.INSTANCE.getSettings().get();
        if (config.enabled()) {
            info.cancel();
        }
    }
}