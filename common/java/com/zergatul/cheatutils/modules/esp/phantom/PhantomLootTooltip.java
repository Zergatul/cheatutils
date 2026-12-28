package com.zergatul.cheatutils.modules.esp.phantom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NullMarked;

import java.util.List;

/** Draws content of a single or double chest near the crosshair. */
@NullMarked
class PhantomLootTooltip {

    private static final Identifier CONTAINER_TEXTURE = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final Identifier SLOT_HIGHLIGHT_BACK_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier SLOT_HIGHLIGHT_FRONT_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_front");

    private static final int CROSSHAIR_MARGIN = 10;
    private static final int COLUMNS = 9;
    private static final int SLOT_SIZE = 18;
    private static final int ITEM_SIZE = 16;
    private static final int WIDTH = 176;
    private static final int BORDER = 6;
    private static final int PADDING = 3;
    // position of the first item inside the tooltip
    private static final int ITEMS_X = 8;
    private static final int ITEMS_Y = BORDER + PADDING + 1;

    private final List<ItemStack> items;
    private final int slotsHeight;
    private final int x;
    private final int y;

    public PhantomLootTooltip(List<ItemStack> items, int guiWidth, int guiHeight) {
        this.items = items;
        this.slotsHeight = items.size() / COLUMNS * SLOT_SIZE;
        int height = BORDER + PADDING + slotsHeight + PADDING + BORDER;
        this.x = Math.max(0, Math.min(guiWidth / 2 + CROSSHAIR_MARGIN, guiWidth - WIDTH));
        this.y = Math.max(0, Math.min(guiHeight / 2 + CROSSHAIR_MARGIN, guiHeight - height));
    }

    /** Returns -1 if there is no slot at this position. */
    public int getSlot(int mouseX, int mouseY) {
        for (int i = 0; i < items.size(); i++) {
            int itemX = getItemX(i);
            int itemY = getItemY(i);
            if (itemX <= mouseX && mouseX < itemX + ITEM_SIZE && itemY <= mouseY && mouseY < itemY + ITEM_SIZE) {
                return i;
            }
        }
        return -1;
    }

    /** @param hovered slot to highlight, or -1 */
    public void render(GuiGraphicsExtractor graphics, int hovered) {
        graphics.nextStratum();

        // texture has 6 rows of slots, take only required parts
        int bodyHeight = PADDING + slotsHeight;
        renderBackground(graphics, 0, 0, BORDER);
        renderBackground(graphics, BORDER, 14, bodyHeight);
        renderBackground(graphics, BORDER + bodyHeight, 125, PADDING);
        renderBackground(graphics, BORDER + bodyHeight + PADDING, 216, BORDER);

        if (hovered >= 0) {
            renderHighlight(graphics, SLOT_HIGHLIGHT_BACK_SPRITE, hovered);
        }

        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (!stack.isEmpty()) {
                graphics.fakeItem(stack, getItemX(i), getItemY(i));
                graphics.itemDecorations(Minecraft.getInstance().font, stack, getItemX(i), getItemY(i));
            }
        }

        if (hovered >= 0) {
            renderHighlight(graphics, SLOT_HIGHLIGHT_FRONT_SPRITE, hovered);
        }
    }

    private void renderBackground(GuiGraphicsExtractor graphics, int offsetY, int textureY, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, CONTAINER_TEXTURE, x, y + offsetY, 0, textureY, WIDTH, height, 256, 256);
    }

    private void renderHighlight(GuiGraphicsExtractor graphics, Identifier sprite, int slot) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, getItemX(slot) - 4, getItemY(slot) - 4, 24, 24);
    }

    private int getItemX(int slot) {
        return x + ITEMS_X + slot % COLUMNS * SLOT_SIZE;
    }

    private int getItemY(int slot) {
        return y + ITEMS_Y + slot / COLUMNS * SLOT_SIZE;
    }
}
