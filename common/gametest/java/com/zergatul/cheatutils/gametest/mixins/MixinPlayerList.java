package com.zergatul.cheatutils.gametest.mixins;

import com.zergatul.cheatutils.gametest.framework.PathFile;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.File;
import java.nio.file.Path;

/** java.io.File cannot point to the in-memory file system. */
@Mixin(PlayerList.class)
public abstract class MixinPlayerList {

    @Redirect(method = "getPlayerStats", at = @At(value = "INVOKE", target = "Ljava/nio/file/Path;toFile()Ljava/io/File;"))
    private File onCreateStatsDirectory(Path path) {
        return new PathFile(path);
    }

    @Redirect(method = "getPlayerStats", at = @At(value = "NEW", target = "(Ljava/io/File;Ljava/lang/String;)Ljava/io/File;"))
    private File onCreateStatsFile(File parent, String child) {
        return new PathFile(parent.toPath().resolve(child));
    }
}