package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.PathFile;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.File;
import java.nio.file.Path;

/** java.io.File cannot point to the in-memory file system. */
@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCache {

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/nio/file/Path;toFile()Ljava/io/File;"))
    private File onCreateDirectory(Path path) {
        return new PathFile(path);
    }
}