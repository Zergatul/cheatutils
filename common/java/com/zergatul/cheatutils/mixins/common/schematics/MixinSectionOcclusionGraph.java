package com.zergatul.cheatutils.mixins.common.schematics;

import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SectionOcclusionGraph.class)
public abstract class MixinSectionOcclusionGraph {

    @Redirect(
            method = "runUpdates",
            at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;contains(J)Z", ordinal = 1))
    private boolean onCheckIfNodeBelongToEmptySectionsSet(LongOpenHashSet set, long index) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return set.contains(index);
        if (!set.contains(index)) {
            return false;
        }
        return !Schematica.INSTANCE.hasBlocksAtSection(index);
    }
}