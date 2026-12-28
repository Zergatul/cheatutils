package com.zergatul.cheatutils.modules.esp.phantom;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NullMarked;

import java.util.List;

/**
 * Shows the same tooltip while Control is pressed. Since this is a screen, vanilla releases the mouse and stops player rotation.
 */
@NullMarked
public class PhantomLootScreen extends Screen {

    private final List<ItemStack> items;

    public PhantomLootScreen(List<ItemStack> items) {
        super(Component.literal("Chest Loot"));
        this.items = items;
    }

    public List<ItemStack> getItems() {
        return items;
    }

    @Override
    public void tick() {
        if (!minecraft.hasControlDown()) {
            onClose();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // no background, the world should stay visible
        minecraft.gui.hud.extractDeferredSubtitles();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        PhantomLootTooltip tooltip = new PhantomLootTooltip(items, width, height);
        int hovered = tooltip.getSlot(mouseX, mouseY);
        tooltip.render(graphics, hovered);
        if (hovered >= 0 && !items.get(hovered).isEmpty()) {
            graphics.setTooltipForNextFrame(font, items.get(hovered), mouseX, mouseY);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }
}
