package com.zergatul.cheatutils.mixins.common.accessors;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(KeyboardHandler.class)
public interface KeyboardHandlerAccessor {

    @Invoker("keyPress")
    void keyPress_CU(long handle, int key, int scanCode, int action, int modifiers);

    @Invoker("charTyped")
    void charTyped_CU(long handle, int codepoint, int modifiers);
}