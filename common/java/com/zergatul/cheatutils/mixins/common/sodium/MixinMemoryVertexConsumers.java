package com.zergatul.cheatutils.mixins.common.sodium;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zergatul.cheatutils.font.VanillaFontRenderer;
import com.zergatul.cheatutils.modules.esp.block.web.BlockModelWebApi;
import net.caffeinemc.mods.sodium.api.vertex.attributes.CommonVertexAttribute;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.VertexFormatDescription;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.20.1: Iris has its own version of Sodium's glyph rendering, which throws an exception if vertex consumer doesn't
 * implement {@link VertexBufferWriter}. Newer versions fall back to vanilla code.
 */
@Mixin(value = { BlockModelWebApi.MemoryVertexConsumer.class, VanillaFontRenderer.FontVertexConsumer.class }, remap = false)
public abstract class MixinMemoryVertexConsumers implements VertexBufferWriter {

    @Override
    public void push(MemoryStack stack, long ptr, int count, VertexFormatDescription format) {
        VertexConsumer consumer = (VertexConsumer) this;

        int positionOffset = format.getElementOffset(CommonVertexAttribute.POSITION);
        int colorOffset = format.getElementOffset(CommonVertexAttribute.COLOR);
        int uvOffset = format.getElementOffset(CommonVertexAttribute.TEXTURE);
        int stride = format.stride();
        for (int i = 0; i < count; i++) {
            long offset = ptr + (long) i * stride;

            consumer.vertex(
                    MemoryUtil.memGetFloat(offset + positionOffset),
                    MemoryUtil.memGetFloat(offset + positionOffset + 4),
                    MemoryUtil.memGetFloat(offset + positionOffset + 8));

            int color = MemoryUtil.memGetInt(offset + colorOffset);
            consumer.color(
                    color & 0xFF,
                    color >>> 8 & 0xFF,
                    color >>> 16 & 0xFF,
                    color >>> 24 & 0xFF);

            consumer.uv(
                    MemoryUtil.memGetFloat(offset + uvOffset),
                    MemoryUtil.memGetFloat(offset + uvOffset + 4));
            consumer.endVertex();
        }
    }
}
