package com.zergatul.cheatutils.mixins.common.phantom;

import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

@Mixin(IOWorker.class)
public abstract class MixinIOWorker {

    // Writes can come from other threads. Remember which server created this worker.
    @Unique
    private final boolean phantom_CU = Thread.currentThread() instanceof PhantomServerThread;

    @Shadow
    public abstract RegionStorageInfo storageInfo();

    @Unique
    private boolean isPhantom_CU() {
        return phantom_CU && storageInfo().level().equals(PhantomMinecraftServer.LEVEL_ID);
    }

    // In 26.2 RegionFileStorage creates a directory and region file even on a read.
    // Phantom worlds have no saved chunks, including when scanning for old terrain.
    @Inject(method = "loadAsync", at = @At("HEAD"), cancellable = true)
    private void onLoad(CallbackInfoReturnable<CompletableFuture<Optional<CompoundTag>>> info) {
        if (isPhantom_CU()) {
            info.setReturnValue(CompletableFuture.completedFuture(Optional.empty()));
        }
    }

    @Inject(method = "scanChunk", at = @At("HEAD"), cancellable = true)
    private void onScan(CallbackInfoReturnable<CompletableFuture<Void>> info) {
        if (isPhantom_CU()) {
            info.setReturnValue(CompletableFuture.completedFuture(null));
        }
    }

    // all chunks, points of interest and entities are written here
    @Inject(
            at = @At("HEAD"),
            method = "store(Lnet/minecraft/world/level/ChunkPos;Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;",
            cancellable = true)
    private void onStore(ChunkPos pos, Supplier<CompoundTag> supplier, CallbackInfoReturnable<CompletableFuture<Void>> info) {
        if (isPhantom_CU()) {
            info.setReturnValue(CompletableFuture.completedFuture(null));
        }
    }
}