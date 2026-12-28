package com.zergatul.cheatutils.mixins.common.phantom;

import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class MixinLevelStorageAccess {

    @Shadow
    public abstract String getLevelId();

    // creates world directory and session.lock
    @Inject(at = @At("HEAD"), method = "createLock", cancellable = true)
    private void onCreateLock(CallbackInfo info) {
        if (Thread.currentThread() instanceof PhantomServerThread && getLevelId().equals(PhantomMinecraftServer.LEVEL_ID)) {
            info.cancel();
        }
    }

    // creates playerdata directory
    @Inject(at = @At("HEAD"), method = "createPlayerStorage", cancellable = true)
    private void onCreatePlayerStorage(CallbackInfoReturnable<PlayerDataStorage> info) {
        if (Thread.currentThread() instanceof PhantomServerThread && getLevelId().equals(PhantomMinecraftServer.LEVEL_ID)) {
            info.setReturnValue(null);
        }
    }
}