package com.zergatul.cheatutils.mixins.common.sodium;

import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import com.zergatul.mixin.MethodArgument;
import com.zergatul.mixin.ModifyInvocationResult;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Sodium classes are not in Minecraft mappings, Minecraft members are remapped explicitly
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class MixinRenderSectionManager {

    @ModifyInvocationResult(
            method = "onSectionAdded",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;hasOnlyAir()Z", remap = true))
    private static boolean onCheckSectionEmpty(
            boolean original,
            @MethodArgument(ordinal = 0) int x,
            @MethodArgument(ordinal = 1) int y,
            @MethodArgument(ordinal = 2) int z
    ) {
        Schematica schematica = Schematica.INSTANCE;
        return original && (!schematica.isBlockRenderingEnabled() || !schematica.hasBlocksAtSection(x, y, z));
    }
}