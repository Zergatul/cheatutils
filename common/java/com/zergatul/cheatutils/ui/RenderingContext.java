package com.zergatul.cheatutils.ui;

import com.zergatul.cheatutils.render.MainFrameBuffer;
import com.zergatul.cheatutils.render.buffers.RenderBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public class RenderingContext {

    private final GuiGraphics graphics;
    private final Matrix4f matrix;
    private final int halfWidth;
    private final int halfHeight;
    private final int itemScale;
    private final int scale;
    private final Font font;
    private final RenderBuffers buffers;
    private final Runnable framebufferSetup;

    private List<ItemStackRenderEntry> itemStacksQueue;

    public RenderingContext(GuiGraphics graphics, Matrix4f matrix, int halfWidth, int halfHeight, int itemScale) {
        this(graphics, matrix, halfWidth, halfHeight, itemScale, MainFrameBuffer::bind);
    }

    public RenderingContext(GuiGraphics graphics, Matrix4f matrix, int halfWidth, int halfHeight, int itemScale, Runnable framebufferSetup) {
        this.graphics = graphics;
        this.matrix = matrix;
        this.halfWidth = halfWidth;
        this.halfHeight = halfHeight;

        Minecraft mc = Minecraft.getInstance();
        this.itemScale = itemScale == 0 ? (int) mc.getWindow().getGuiScale() : itemScale;
        this.scale = (int) mc.getWindow().getGuiScale(); // currently it is always integer
        this.font = mc.font;
        this.buffers = new RenderBuffers();
        this.framebufferSetup = framebufferSetup;
    }

    public GuiGraphics getGraphics() {
        return graphics;
    }

    public RenderBuffers getBuffers() {
        return buffers;
    }

    public Matrix4f getMatrix() {
        return matrix;
    }

    public int getScale() {
        return scale;
    }

    public int getItemScale() {
        return itemScale;
    }

    public void queueItemStackRender(LivingEntity entity, ItemStack itemStack, int x, int y) {
        if (itemStacksQueue == null) {
            itemStacksQueue = new ArrayList<>(6);
        }
        itemStacksQueue.add(new ItemStackRenderEntry(entity, itemStack, x, y));
    }

    public void render(Element element, int x, int y, HorizontalAlign hAlign, VerticalAlign vAlign) {
        element.measure(this);

        int width = element.getMeasuredWidth();
        int height = element.getMeasuredHeight();

        switch (hAlign) {
            case LEFT -> {}
            case CENTER -> x -= width / 2;
            case RIGHT -> x -= width;
        }

        switch (vAlign) {
            case TOP -> {}
            case MIDDLE -> y -= height / 2;
            case BOTTOM -> y -= height;
        }

        element.layout(x, y, width, height);
        reset();
        element.render(this);

        buffers.render(matrix, framebufferSetup);

        if (itemStacksQueue != null) {
            graphics.pose().pushPose();
            for (ItemStackRenderEntry entry : itemStacksQueue) {
                graphics.pose().setIdentity();
                graphics.pose().translate(1d * (entry.x + halfWidth) / scale, 1d * (entry.y + halfHeight) / scale, 0);
                // 1.21.1: GUI items are rendered as models, not through an item atlas, so scaling the pose is enough
                float itemPoseScale = (float) itemScale / scale;
                graphics.pose().scale(itemPoseScale, itemPoseScale, itemPoseScale);
                if (entry.entity != null) {
                    graphics.renderItem(entry.entity, entry.itemStack, 0, 0, 0);
                } else {
                    graphics.renderFakeItem(entry.itemStack, 0, 0, 0);
                }
                graphics.renderItemDecorations(font, entry.itemStack, 0, 0);
            }
            graphics.pose().popPose();
        }
    }

    private void reset() {
        if (itemStacksQueue != null) {
            itemStacksQueue.clear();
        }
    }

    private record ItemStackRenderEntry(LivingEntity entity, ItemStack itemStack, int x, int y) {}
}