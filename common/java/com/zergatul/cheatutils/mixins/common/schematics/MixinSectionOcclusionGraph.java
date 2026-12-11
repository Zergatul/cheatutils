package com.zergatul.cheatutils.mixins.common.schematics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionOcclusionGraph.class)
public abstract class MixinSectionOcclusionGraph {

    // TODO : improve performance with more low level mixin
    @WrapOperation(
            method = "runUpdates",
            at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;contains(J)Z", ordinal = 1))
    private boolean onCheckIfNodeBelongToEmptySectionsSet(LongOpenHashSet instance, long key, Operation<Boolean> original) {
        if (!original.call(instance, key)) {
            return false;
        }
        return !Schematica.INSTANCE.hasBlocksAtSection(key);
    }
}