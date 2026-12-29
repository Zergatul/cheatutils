package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.helpers.MixinClientPacketListenerHelper;
import com.zergatul.cheatutils.modules.scripting.Debugging;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import com.zergatul.cheatutils.modules.utilities.privacy.ResourcePackUrl;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.net.URL;

@Mixin(ClientCommonPacketListenerImpl.class)
public class MixinClientCommonPacketListenerImpl {

    @Shadow
    @Final
    protected Connection connection;

    @ModifyArg(
            method = "handleDisconnect(Lnet/minecraft/network/protocol/common/ClientboundDisconnectPacket;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;disconnect(Lnet/minecraft/network/chat/Component;)V"),
            index = 0)
    private Component onDisconnect(Component component) {
        if (MixinClientPacketListenerHelper.appendDisconnectMessage == null) {
            return component;
        }

        MutableComponent replacement = MutableComponent.create(component.getContents());
        String message = MixinClientPacketListenerHelper.appendDisconnectMessage;
        MixinClientPacketListenerHelper.appendDisconnectMessage = null;
        return replacement.append("\n").append(message);
    }

    @Inject(
            method = "handleResourcePackPush",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER))
    private void onBeforePushResourcePack(ClientboundResourcePackPushPacket packet, CallbackInfo info) {
        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        if (!config.logResourcePackDetails()) {
            return;
        }

        Debugging.INSTANCE.addMessage(String.format(
                "Requested resource pack:\n\tURL=%s\n\tUUID=%s\n\tHash=%s\n\tRequired=%s\n\tPrompt=%s",
                packet.url(),
                packet.id(),
                packet.hash(),
                packet.required(),
                packet.prompt().orElse(Component.empty()).getString()));
    }

    @Inject(
            method = "handleResourcePackPush",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;)V"),
            cancellable = true)
    private void onPushResourcePackInvalidUrl(ClientboundResourcePackPushPacket packet, CallbackInfo info) {
        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        Privacy privacy = Privacy.INSTANCE;

        if (!privacy.shouldDisconnectOnMaliciousResourcePack(config)) {
            return;
        }

        Component message = Component.literal("")
                .append(Component.literal("Server sent invalid resource pack URL: ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(packet.url()).withStyle(ChatFormatting.GREEN));
        this.connection.disconnect(privacy.createDisconnectMessage(message));
        info.cancel();
    }

    @Inject(
            method = "handleResourcePackPush",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/common/ClientboundResourcePackPushPacket;hash()Ljava/lang/String;"),
            cancellable = true)
    private void onPushResourcePackValidUrl(
            ClientboundResourcePackPushPacket packet,
            CallbackInfo info,
            @Local(ordinal = 0) LocalRef<URL> url
    ) {
        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        Privacy privacy = Privacy.INSTANCE;

        if (!privacy.shouldDisconnectOnMaliciousResourcePack(config)) {
            return;
        }

        Connection source = this.connection;
        try {
            url.set(ResourcePackUrl.protect(url.get(), reason -> Minecraft.getInstance().execute(() -> {
                if (source.isConnected()) {
                    source.disconnect(privacy.createDisconnectMessage(Component.literal(reason)));
                }
            })));
        } catch (IOException e) {
            source.disconnect(privacy.createDisconnectMessage(Component.literal(e.getMessage())));
            info.cancel();
        }
    }

    @ModifyExpressionValue(
            method = "handleResourcePackPush",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerData;getResourcePackStatus()Lnet/minecraft/client/multiplayer/ServerData$ServerPackStatus;"))
    private ServerData.ServerPackStatus onModifyServerPackStatus(ServerData.ServerPackStatus original) {
        if (original != ServerData.ServerPackStatus.ENABLED) {
            return original;
        }

        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        return config.alwaysPromptOnResourcePack() ? ServerData.ServerPackStatus.PROMPT : original;
    }
}