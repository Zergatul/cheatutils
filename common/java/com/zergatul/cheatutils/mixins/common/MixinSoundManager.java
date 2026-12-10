package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.hacks.ElytraFly;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import net.minecraft.client.resources.sounds.ElytraOnPlayerSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public abstract class MixinSoundManager {

    @Inject(at = @At("HEAD"), method = "play", cancellable = true)
    private void onPlay(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        if (instance instanceof ElytraOnPlayerSoundInstance) {
            if (!ElytraFly.INSTANCE.shouldPlaySound()) {
                info.cancel();
            }
        }
    }
}