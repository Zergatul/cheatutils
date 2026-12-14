package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldCreationUiState.class)
public abstract class MixinWorldCreationUiState {

    @Shadow
    private GameRules gameRules;

    // Set the default before the test applies its own worldBuilder().adjustSettings(...).
    @Inject(method = "<init>", at = @At("RETURN"))
    private void disableAdvancementAnnouncements(CallbackInfo info) {
        gameRules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, null);
    }
}