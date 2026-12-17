package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.esp.FreeCam;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.renderer.debug.ChunkBorderRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkBorderRenderer.class)
public abstract class MixinChunkBorderRenderer {

    // 1.21.1: the renderer takes the chunk of the camera entity
    @ModifyInvocationResult(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private static ChunkPos func(ChunkPos original) {
        if (FreeCam.instance.isActive()) {
            return new ChunkPos(BlockPos.containing(FreeCam.instance.getX(), FreeCam.instance.getY(), FreeCam.instance.getZ()));
        } else {
            return original;
        }
    }
}