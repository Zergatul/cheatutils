package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.SectionBufferBuilderPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.ArrayBlockingQueue;

@Mixin(SectionBufferBuilderPool.class)
public interface SectionBufferBuilderPoolAccessor {

    @Accessor("freeBuffers")
    ArrayBlockingQueue<SectionBufferBuilderPack> getFreeBuffers_Test();
}
