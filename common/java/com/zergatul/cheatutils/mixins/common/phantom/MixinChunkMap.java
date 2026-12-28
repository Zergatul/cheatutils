package com.zergatul.cheatutils.mixins.common.phantom;

import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {

    @Shadow
    @Final
    private ServerLevel level;

    // vanilla saves chunks when it unloads them
    @Inject(at = @At("HEAD"), method = "save", cancellable = true)
    private void onSave(ChunkAccess chunk, CallbackInfoReturnable<Boolean> info) {
        if (level.getServer() instanceof PhantomMinecraftServer) {
            info.setReturnValue(false);
        }
    }
}