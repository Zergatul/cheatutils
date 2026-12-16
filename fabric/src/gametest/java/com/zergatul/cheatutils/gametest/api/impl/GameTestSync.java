package com.zergatul.cheatutils.gametest.api.impl;

import io.netty.buffer.ByteBuf;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Marker payload for {@code waitForClientboundPackets} and {@code waitForServerboundPackets}, as in API 6.x. A
 * connection processes packets in order, so once the marker is handled, everything sent before it is handled too.
 */
public enum GameTestSync implements CustomPacketPayload {
    INSTANCE;

    public static final Type<GameTestSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("cheatutils-gametest", "sync"));
    public static final StreamCodec<ByteBuf, GameTestSync> CODEC = StreamCodec.unit(INSTANCE);

    // set on the receiving side's main thread, read there by waitFor
    static volatile boolean receivedByClient;
    static volatile boolean receivedByServer;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Client entrypoint of the game test mod, the integrated server shares these registrations. */
    public static class Initializer implements ClientModInitializer {

        @Override
        public void onInitializeClient() {
            PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
            PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
            ClientPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> receivedByClient = true);
            ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> receivedByServer = true);
        }
    }
}
