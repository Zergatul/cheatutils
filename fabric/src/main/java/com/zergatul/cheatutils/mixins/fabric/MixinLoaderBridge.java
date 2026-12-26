package com.zergatul.cheatutils.mixins.fabric;

import com.zergatul.cheatutils.common.LoaderBridge;
import com.zergatul.cheatutils.fabric.FabricLoaderBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = LoaderBridge.class, remap = false)
public interface MixinLoaderBridge {

    /**
     * @author Zergatul
     * @reason Mixin 0.8.5 doesn't support injectors in interface mixins
     */
    @Overwrite
    static LoaderBridge create() {
        return FabricLoaderBridge.INSTANCE;
    }
}