package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.visuals.BlockEntityDistance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(BlockEntityRenderer.class)
public interface MixinBlockEntityRenderer {

    /**
     * @author Zergatul
     * @reason Mixin 0.8.5 doesn't support injectors in interface mixins
     */
    @Overwrite
    default int getViewDistance() {
        return BlockEntityDistance.VIEW_DISTANCE_CACHED;
    }
}