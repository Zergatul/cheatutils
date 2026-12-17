package com.zergatul.cheatutils.mixins.forge;

import com.zergatul.cheatutils.modules.hacks.InvMove;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 1.21.1-only: Forge 1.21.11 returns false for unhandled keys and lets KeyboardHandler continue
@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreen {

    @Inject(method = "keyPressed(III)Z", at = @At("TAIL"), cancellable = true)
    private void onKeyPressedUnhandled(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> info) {
        if (InvMove.instance.shouldPassEvents((Screen) (Object) this)) {
            info.setReturnValue(false);
        }
    }
}