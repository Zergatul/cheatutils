package com.zergatul.cheatutils.mixins.common;

import com.zergatul.mixin.InvokeArgument;
import com.zergatul.mixin.LocalVariable;
import com.zergatul.mixin.ModifyArgument;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.DownloadedPackSource;
import net.minecraft.util.ProgressListener;
import org.apache.commons.io.FileUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

@Mixin(DownloadedPackSource.class)
public abstract class MixinDownloadedPackSource {

    // 1.20.1: HttpUtil can fail reading a null error stream before calling stop(). The progress
    // screen pauses singleplayer, preventing the client from processing the disconnect.
    @ModifyInvocationResult(
            method = "downloadAndSelectResourcePack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/HttpUtil;downloadTo(Ljava/io/File;Ljava/net/URL;Ljava/util/Map;ILnet/minecraft/util/ProgressListener;Ljava/net/Proxy;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<?> onDownload(CompletableFuture<?> download, @InvokeArgument ProgressListener progress) {
        return download.whenComplete((result, failure) -> {
            if (failure != null) {
                Minecraft.getInstance().execute(progress::stop);
            }
        });
    }

    // When Privacy blocks the download, it closes the connection.
    // Vanilla screen about failed download would hide the screen with disconnect reason.
    @ModifyArgument(
            method = "downloadAndSelectResourcePack",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;exceptionallyCompose(Ljava/util/function/Function;)Ljava/util/concurrent/CompletableFuture;"))
    private static Function<Throwable, CompletionStage<Void>> onHandleFailedDownload(
            Function<Throwable, CompletionStage<Void>> showError,
            @LocalVariable(ordinal = 0) File file
    ) {
        // Cancelling currentDownload on logout does not cancel this earlier stage. Check the
        // original listener on the client thread before vanilla can clear another server's pack.
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener source = minecraft.getConnection();
        return failure -> CompletableFuture.completedFuture(failure).thenComposeAsync(throwable -> {
            if (source == null || source != minecraft.getConnection() || !source.getConnection().isConnected()) {
                FileUtils.deleteQuietly(file);
                return CompletableFuture.failedFuture(throwable);
            } else {
                return showError.apply(throwable);
            }
        }, minecraft);
    }
}
