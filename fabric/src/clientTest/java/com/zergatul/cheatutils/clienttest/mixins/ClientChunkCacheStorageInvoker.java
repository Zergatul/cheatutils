package com.zergatul.cheatutils.clienttest.mixins;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientChunkCache.Storage.class)
public interface ClientChunkCacheStorageInvoker {

    @Invoker("getIndex")
    int getIndex_Test(int chunkX, int chunkZ);

    @Invoker("inRange")
    boolean inRange_Test(int chunkX, int chunkZ);

    @Invoker("replace")
    void replace_Test(int index, LevelChunk chunk);
}