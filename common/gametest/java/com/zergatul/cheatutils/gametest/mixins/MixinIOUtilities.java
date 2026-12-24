package com.zergatul.cheatutils.gametest.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.nio.file.CopyOption;
import java.nio.file.StandardCopyOption;

/**
 * NeoForge only, ignored by other mod loaders. Used for all SavedData files.
 * Atomic move replaces existing file on a real disk, but not in the in-memory file system.
 */
@Pseudo
@Mixin(targets = "net.neoforged.neoforge.common.IOUtilities", remap = false)
public abstract class MixinIOUtilities {

    @ModifyArg(
            method = "atomicWrite",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/nio/file/Files;move(Ljava/nio/file/Path;Ljava/nio/file/Path;[Ljava/nio/file/CopyOption;)Ljava/nio/file/Path;"))
    private static CopyOption[] onMove(CopyOption[] options) {
        return new CopyOption[] { StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE };
    }
}