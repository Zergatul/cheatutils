package com.zergatul.cheatutils.mixins.common.sodium;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.caffeinemc.mods.sodium.api.vertex.attributes.CommonVertexAttribute;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.VertexFormatDescription;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = EntityEsp.VertexConsumerWrapper.class, remap = false)
public abstract class MixinEntityEspVertexConsumerWrapper implements VertexBufferWriter {

    @Shadow(remap = false)
    @Final
    private VertexConsumer consumer;

    @Shadow(remap = false)
    @Final
    private VertexConsumer outline;

    @Shadow(remap = false)
    @Final
    private VertexConsumer overlay;

    @Override
    public boolean canUseIntrinsics() {
        return VertexBufferWriter.tryOf(this.consumer) != null;
    }

    @Override
    public void push(MemoryStack stack, long ptr, int count, VertexFormatDescription format) {
        VertexBufferWriter.copyInto(VertexBufferWriter.of(this.consumer), stack, ptr, count, format);

        int positionOffset = format.getElementOffset(CommonVertexAttribute.POSITION);
        int uvOffset = format.getElementOffset(CommonVertexAttribute.TEXTURE);
        int stride = format.stride();
        for (int i = 0; i < count; i++) {
            long offset = ptr + (long) i * stride;
            float x = MemoryUtil.memGetFloat(offset + positionOffset);
            float y = MemoryUtil.memGetFloat(offset + positionOffset + 4);
            float z = MemoryUtil.memGetFloat(offset + positionOffset + 8);
            float u = MemoryUtil.memGetFloat(offset + uvOffset);
            float v = MemoryUtil.memGetFloat(offset + uvOffset + 4);
            if (this.outline != null) {
                this.outline.vertex(x, y, z).uv(u, v).endVertex();
            }
            if (this.overlay != null) {
                this.overlay.vertex(x, y, z).uv(u, v).endVertex();
            }
        }
    }
}