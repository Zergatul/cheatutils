package com.zergatul.cheatutils.gametest.mixins;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Accessor("renderChunksInFrustum")
    ObjectArrayList<RenderChunkInfoAccessor> getVisibleSections_Test();
}