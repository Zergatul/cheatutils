package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.modules.scripting.Debugging;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import com.zergatul.cheatutils.modules.utilities.privacy.ResourcePackUrl;
import com.zergatul.mixin.LocalVariable;
import com.zergatul.mixin.ModifyArgument;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundResourcePackPacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.net.URL;

// handleResourcePack runs on the network thread, only confirmation screen is created on the client thread
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListenerResourcePack {

    @Unique
    private static @Nullable String promptUrl_CU; // client thread only

    @Shadow
    @Final
    private Connection connection;

    @Inject(method = "handleResourcePack", at = @At("HEAD"))
    private void onBeforeResourcePack(ClientboundResourcePackPacket packet, CallbackInfo info) {
        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        if (!config.logResourcePackDetails()) {
            return;
        }

        Component prompt = packet.getPrompt();
        Debugging.INSTANCE.addMessage(String.format(
                "Requested resource pack:\n\tURL=%s\n\tHash=%s\n\tRequired=%s\n\tPrompt=%s",
                packet.getUrl(),
                packet.getHash(),
                packet.isRequired(),
                prompt == null ? "" : prompt.getString()));
    }

    // vanilla handles null as invalid url, see next injector
    @ModifyVariable(method = "handleResourcePack", at = @At("STORE"), ordinal = 0)
    private @Nullable URL onResourcePackUrl(@Nullable URL url) {
        if (url == null) {
            return null;
        }

        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        Privacy privacy = Privacy.INSTANCE;
        if (!privacy.shouldDisconnectOnMaliciousResourcePack(config)) {
            return url;
        }

        Connection source = this.connection;
        try {
            // callback runs on the download thread, see MixinDownloadedPackSource
            return ResourcePackUrl.protect(url, reason -> {
                if (source.isConnected()) {
                    source.disconnect(privacy.createDisconnectMessage(Component.literal(reason)));
                }
            });
        } catch (IOException e) {
            source.disconnect(privacy.createDisconnectMessage(Component.literal(e.getMessage())));
            return null;
        }
    }

    @Inject(
            method = "handleResourcePack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/game/ServerboundResourcePackPacket$Action;)V", ordinal = 0),
            cancellable = true)
    private void onResourcePackInvalidUrl(ClientboundResourcePackPacket packet, CallbackInfo info) {
        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        Privacy privacy = Privacy.INSTANCE;
        if (!privacy.shouldDisconnectOnMaliciousResourcePack(config)) {
            return;
        }

        // if url was blocked, connection is already closed with another reason
        if (this.connection.isConnected()) {
            Component message = Component.literal("")
                    .append(Component.literal("Server sent invalid resource pack URL: ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(packet.getUrl()).withStyle(ChatFormatting.GREEN));
            this.connection.disconnect(privacy.createDisconnectMessage(message));
        }
        info.cancel();
    }

    @ModifyInvocationResult(
            method = "handleResourcePack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerData;getResourcePackStatus()Lnet/minecraft/client/multiplayer/ServerData$ServerPackStatus;"))
    private static ServerData.ServerPackStatus onModifyServerPackStatus(ServerData.ServerPackStatus original) {
        if (original != ServerData.ServerPackStatus.ENABLED) {
            return original;
        }

        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        return config.alwaysPromptOnResourcePack() ? ServerData.ServerPackStatus.PROMPT : original;
    }

    @ModifyArgument(
            method = "handleResourcePack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;execute(Ljava/lang/Runnable;)V"))
    private static Runnable onShowResourcePackPrompt(Runnable showPrompt, @LocalVariable(ordinal = 0) ClientboundResourcePackPacket packet) {
        return () -> {
            promptUrl_CU = packet.getUrl();
            try {
                showPrompt.run();
            } finally {
                promptUrl_CU = null;
            }
        };
    }

    @Inject(method = "preparePackPrompt", at = @At("RETURN"), cancellable = true)
    private static void onPreparePackPrompt(Component line, @Nullable Component prompt, CallbackInfoReturnable<Component> info) {
        String url = promptUrl_CU;
        if (url == null || !Privacy.INSTANCE.getSettings().get().displayResourcePackUrls()) {
            return;
        }

        info.setReturnValue(Component.empty()
                .append(info.getReturnValue())
                .append("\n\n")
                .append(Component.literal(url).withStyle(ChatFormatting.AQUA)));
    }
}