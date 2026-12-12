package com.zergatul.cheatutils.mixins.common.schematics;

import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import com.zergatul.mixin.InvokeArgument;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionOcclusionGraph.class)
public abstract class MixinSectionOcclusionGraph {

    @ModifyInvocationResult(
            method = "runUpdates",
            at = @At(
                    value = "INVOKE",
                    target = "Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;contains(J)Z",
                    ordinal = 1))
    private static boolean onModifyNodeBelongingToEmptySectionsSet(boolean original, @InvokeArgument long key) {
        return original && !Schematica.INSTANCE.hasBlocksAtSection(key);
    }
}