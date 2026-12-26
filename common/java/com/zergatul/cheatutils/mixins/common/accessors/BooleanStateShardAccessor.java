package com.zergatul.cheatutils.mixins.common.accessors;

import net.minecraft.client.renderer.RenderStateShard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderStateShard.BooleanStateShard.class)
public interface BooleanStateShardAccessor {

    @Accessor("enabled")
    boolean isEnabled_CU();
}