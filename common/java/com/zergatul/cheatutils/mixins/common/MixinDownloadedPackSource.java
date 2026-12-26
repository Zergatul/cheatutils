package com.zergatul.cheatutils.mixins.common;

import com.zergatul.mixin.LocalVariable;
import com.zergatul.mixin.ModifyArgument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.DownloadedPackSource;
import org.apache.commons.io.FileUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

@Mixin(DownloadedPackSource.class)
public abstract class MixinDownloadedPackSource {

    // When Privacy blocks the download, it closes the connection.
    // Vanilla screen about failed download would hide the screen with disconnect reason.
    @ModifyArgument(
            method = "downloadAndSelectResourcePack",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;exceptionallyCompose(Ljava/util/function/Function;)Ljava/util/concurrent/CompletableFuture;"))
    private static Function<Throwable, CompletionStage<Void>> onHandleFailedDownload(
            Function<Throwable, CompletionStage<Void>> showError,
            @LocalVariable(ordinal = 0) File file
    ) {
        return throwable -> {
            ClientPacketListener listener = Minecraft.getInstance().getConnection();
            if (listener == null || !listener.getConnection().isConnected()) {
                FileUtils.deleteQuietly(file);
                return CompletableFuture.failedFuture(throwable);
            } else {
                return showError.apply(throwable);
            }
        };
    }
}
