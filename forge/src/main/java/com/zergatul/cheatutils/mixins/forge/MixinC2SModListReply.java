package com.zergatul.cheatutils.mixins.forge;

import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import net.minecraftforge.network.HandshakeMessages;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = HandshakeMessages.C2SModListReply.class, remap = false)
public abstract class MixinC2SModListReply {

    @Shadow
    private List<String> mods;

    @Inject(at = @At("TAIL"), method = "<init>()V")
    private void onCreate(CallbackInfo info) {
        if (Privacy.INSTANCE.getSettings().get().hideFromModVersions()) {
            this.mods.remove(Constants.MOD_ID);
        }
    }
}