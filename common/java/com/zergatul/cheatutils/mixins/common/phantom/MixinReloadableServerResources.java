package com.zergatul.cheatutils.mixins.common.phantom;

import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import net.minecraft.core.Registry;
import net.minecraft.server.ReloadableServerResources;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ReloadableServerResources.class)
public abstract class MixinReloadableServerResources {

    @Shadow
    @Final
    private List<Registry.PendingTags<?>> postponedTags;

    // vanilla code changes tags and item components used by the client
    @Inject(at = @At("HEAD"), method = "updateComponentsAndStaticRegistryTags", cancellable = true)
    private void onUpdateComponentsAndStaticRegistryTags(CallbackInfo info) {
        if (Thread.currentThread() instanceof PhantomServerThread) {
            postponedTags.forEach(PhantomMinecraftServer::bindTags);
            info.cancel();
        }
    }
}