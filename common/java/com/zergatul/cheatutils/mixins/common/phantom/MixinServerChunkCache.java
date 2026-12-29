package com.zergatul.cheatutils.mixins.common.phantom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.file.Path;

@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCache {

    @WrapOperation(
            method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/FileUtil;createDirectoriesSafe(Ljava/nio/file/Path;)V"))
    private void onInitCreateDataDirectory(Path path, Operation<Void> operation, @Local(argsOnly = true) LevelStorageSource.LevelStorageAccess storage) {
        if (!(Thread.currentThread() instanceof PhantomServerThread) || !storage.getLevelId().equals(PhantomMinecraftServer.LEVEL_ID)) {
            operation.call(path);
        }
    }
}