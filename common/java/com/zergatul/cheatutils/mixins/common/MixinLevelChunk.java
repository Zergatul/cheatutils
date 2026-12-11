package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.utilities.WorldDownload;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class MixinLevelChunk {

    @Inject(at = @At("TAIL"), method = "replaceWithPacketData")
    private void onAfterReplaceWithPacketData(int chunkX, int chunkZ, ClientboundLevelChunkPacketData chunkData, CallbackInfo info) {
        if (PanicModeState.isActive(PanicModeCategory.WORLD)) return;
        WorldDownload.INSTANCE.onChunkFilledFromPacket((LevelChunk) (Object) this);
    }
}