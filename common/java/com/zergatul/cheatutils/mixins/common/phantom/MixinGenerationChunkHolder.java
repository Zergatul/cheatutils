package com.zergatul.cheatutils.mixins.common.phantom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zergatul.cheatutils.mixins.common.accessors.ChunkMapAccessor;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GeneratingChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

@Mixin(GenerationChunkHolder.class)
public abstract class MixinGenerationChunkHolder {

    // vanilla reports generation exceptions through the static field, and this crashes the client
    @WrapOperation(
            method = "applyStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/GeneratingChunkMap;applyStep(Lnet/minecraft/server/level/GenerationChunkHolder;Lnet/minecraft/world/level/chunk/status/ChunkStep;Lnet/minecraft/util/StaticCache2D;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkAccess> onApplyStep(
            GeneratingChunkMap chunkMap,
            GenerationChunkHolder holder,
            ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache,
            Operation<CompletableFuture<ChunkAccess>> operation
    ) {
        if (!(chunkMap instanceof ChunkMap map) || !(((ChunkMapAccessor) map).getLevel_CU().getServer() instanceof PhantomMinecraftServer server)) {
            return operation.call(chunkMap, holder, step, cache);
        }

        CompletableFuture<ChunkAccess> future;
        try {
            future = operation.call(chunkMap, holder, step, cache);
        } catch (Throwable throwable) {
            future = CompletableFuture.failedFuture(throwable);
        }

        // null means that chunk is not available: thread that waits for the chunk fails instead
        return future.exceptionally(throwable -> {
            server.onGenerationFailure(throwable);
            return null;
        });
    }
}