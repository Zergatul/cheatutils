package com.zergatul.cheatutils.mixins.common.sodium;

import com.zergatul.cheatutils.modules.esp.FreeCam;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Sodium classes are not in Minecraft mappings, Minecraft members are remapped explicitly
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class MixinSodiumWorldRenderer {

    @ModifyVariable(
            method = "setupTerrain",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0)
    // Sodium 0.8 decides occlusion culling itself, and disables it for spectator inside solid block, like vanilla
    private boolean onOverrideIsSpectator(boolean spectator) {
        if (FreeCam.INSTANCE.isActive()) {
            return true;
        } else {
            return spectator;
        }
    }
}