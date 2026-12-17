package com.zergatul.cheatutils.mixins.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.modules.hacks.InvMove;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class MixinKeyboardHandler {

    @Final
    @Shadow
    private Minecraft minecraft;

    @Inject(
            method = "keyPress",
            at = @At("TAIL"))
    private void onKeyPress(long handle, int keyCode, int scanCode, int action, int modifiers, CallbackInfo info) {
        if (handle == this.minecraft.getWindow().getWindow() && action != 0) {
            InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
            // 1.21.1: no keyDebugModifier, F3 is hard-coded in KeyboardHandler
            if (this.minecraft.screen != null && InvMove.instance.shouldPassEvents(this.minecraft.screen)) {
                if (InvMove.instance.isContainerScreenKey(key)) {
                    return;
                }
                KeyMapping.set(key, true);
                KeyMapping.click(key);
            }
        }
    }
}