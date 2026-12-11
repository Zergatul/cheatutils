package com.zergatul.cheatutils.mixins.forge;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zergatul.cheatutils.collections.TaggedArrayList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.PreRenderTooltipEvent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(GuiGraphicsExtractor.class)
public abstract class MixinGuiGraphicsExtractor {

    @Inject(
            at = @At("HEAD"),
            method = "tooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;ILnet/minecraft/world/item/ItemStack;)V",
            cancellable = true)
    private void onBeforeRenderTooltip(
            Font font,
            List<ClientTooltipComponent> lines,
            int x, int y,
            ClientTooltipPositioner positioner,
            @Nullable Identifier style,
            int linesBeforeExtraSpace,
            ItemStack tooltipStack,
            CallbackInfo info
    ) {
        if (lines.isEmpty()) {
            return;
        }

        ItemStack itemStack = getTooltipStack_CU(lines, tooltipStack);
        if (!itemStack.isEmpty() && Events.PreRenderTooltip.trigger(new PreRenderTooltipEvent((GuiGraphicsExtractor) (Object) this, itemStack, x, y))) {
            info.cancel();
        }
    }

    @ModifyExpressionValue(
            method = "tooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;ILnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;positionTooltip(IIIIII)Lorg/joml/Vector2ic;"))
    private static Vector2ic onTooltipPositioned(Vector2ic position) {
        Events.TooltipPositioned.trigger(position);
        return position;
    }

    @Inject(
            at = @At("TAIL"),
            method = "tooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;ILnet/minecraft/world/item/ItemStack;)V")
    private void onAfterRenderTooltipInternal(
            Font font,
            List<ClientTooltipComponent> lines,
            int x, int y,
            ClientTooltipPositioner positioner,
            @Nullable Identifier style,
            int linesBeforeExtraSpace,
            ItemStack tooltipStack,
            CallbackInfo info
    ) {
        if (lines.isEmpty()) {
            return;
        }

        if (!getTooltipStack_CU(lines, tooltipStack).isEmpty()) {
            Events.PostRenderTooltip.trigger();
        }
    }

    @Unique
    private static ItemStack getTooltipStack_CU(List<ClientTooltipComponent> lines, ItemStack tooltipStack) {
        if (!tooltipStack.isEmpty()) {
            return tooltipStack;
        }
        // Manually rendered tooltips, including locked shulker previews, carry their item in the list.
        if (lines instanceof TaggedArrayList<?, ?> tagged && tagged.getTag() instanceof ItemStack itemStack) {
            return itemStack;
        }
        return ItemStack.EMPTY;
    }
}