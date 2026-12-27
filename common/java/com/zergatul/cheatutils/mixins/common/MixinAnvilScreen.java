package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.utilities.Privacy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilScreen.class)
public abstract class MixinAnvilScreen {

    // setValue fires the rename callback even when the player hasn't typed anything.
    @Inject(method = "slotChanged", at = @At("HEAD"), cancellable = true)
    private void onSlotChanged(AbstractContainerMenu menu, int slot, ItemStack stack, CallbackInfo info) {
        if (slot != 0 || stack.isEmpty() || !stack.hasCustomHoverName()) {
            return;
        }
        // 1.20.1: getHoverName removes invalid display.Name NBT and returns the item's translated default.
        Component name = stack.getHoverName();
        if (stack.hasCustomHoverName()) {
            Privacy.INSTANCE.checkAnvilName(name).ifPresent(reason -> {
                Minecraft.getInstance().player.connection.getConnection().disconnect(reason);
                info.cancel();
            });
        }
    }
}