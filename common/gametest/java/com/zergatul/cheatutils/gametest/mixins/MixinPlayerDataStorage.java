package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.PathFile;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.File;
import java.nio.file.Path;

/** The only place in the world storage that still uses java.io.File, which cannot point to the in-memory file system. */
@Mixin(PlayerDataStorage.class)
public abstract class MixinPlayerDataStorage {

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/nio/file/Path;toFile()Ljava/io/File;"))
    private File onCreateDirectory(Path path) {
        return new PathFile(path);
    }

    @Redirect(
            method = "load(Lnet/minecraft/server/players/NameAndId;Ljava/lang/String;)Ljava/util/Optional;",
            at = @At(value = "NEW", target = "(Ljava/io/File;Ljava/lang/String;)Ljava/io/File;"))
    private File onCreateFile(File parent, String child) {
        return new PathFile(parent.toPath().resolve(child));
    }
}