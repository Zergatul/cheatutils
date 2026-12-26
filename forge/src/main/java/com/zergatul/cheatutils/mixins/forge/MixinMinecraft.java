package com.zergatul.cheatutils.mixins.forge;

import com.zergatul.cheatutils.common.ModLifecycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    // Mixin 0.8.5 supports only RETURN for constructors
    @Inject(method = "<init>", at = @At("RETURN"))
    private void onClientCreated(GameConfig gameConfig, CallbackInfo info) {
        ModLifecycle.onClientCreated();
    }
}