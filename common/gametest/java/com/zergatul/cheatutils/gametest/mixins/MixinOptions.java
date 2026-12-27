package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Options which are used before the first test starts. GameTestRunner sets the rest. */
@Mixin(Options.class)
public abstract class MixinOptions {

    @Shadow
    public boolean onboardAccessibility;

    @Shadow
    public abstract OptionInstance<Double> getSoundSourceOptionInstance(SoundSource source);

    @Inject(method = "<init>", at = @At("TAIL"))
    private void onCreated(CallbackInfo info) {
        // open the title screen instead of the narrator prompt
        this.onboardAccessibility = false;
        this.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
    }
}