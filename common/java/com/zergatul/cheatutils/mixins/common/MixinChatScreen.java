package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.ChatUtilitiesConfig;
import com.zergatul.cheatutils.modules.utilities.ChatUtilities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class MixinChatScreen {

    @Shadow
    protected EditBox input;

    @Shadow
    private int historyPos;

    @Inject(
            method = "keyPressed",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", ordinal = 1),
            cancellable = true)
    private void onAfterHandleChatInput(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> info) {
        ChatUtilitiesConfig config = ChatUtilities.INSTANCE.getSettings().get();
        if (config.dontCloseChatOnEnter()) {
            if (!this.input.getValue().isEmpty()) {
                this.input.setValue("");
                this.historyPos = Minecraft.getInstance().gui.getChat().getRecentChat().size();
                info.setReturnValue(true);
            }
        }
    }
}