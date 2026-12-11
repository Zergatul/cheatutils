package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.hacks.InvMove;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class MixinGui {

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;releaseAll()V"))
    private void onSetScreenBeforeReleasingAllKeys(Screen newScreen, CallbackInfo info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        InvMove.INSTANCE.onOpenScreenStoreKeys(newScreen);
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;releaseAll()V", shift = At.Shift.AFTER))
    private void onSetScreenAfterReleasingAllKeys(Screen newScreen, CallbackInfo info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        InvMove.INSTANCE.onOpenScreenRestoreKeys(newScreen);
    }
}