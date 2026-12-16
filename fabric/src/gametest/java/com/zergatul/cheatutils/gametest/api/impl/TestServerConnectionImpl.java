package com.zergatul.cheatutils.gametest.api.impl;

import com.zergatul.cheatutils.gametest.api.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestClientWorldContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

import java.util.Objects;

final class TestServerConnectionImpl implements TestServerConnection {

    private final TestClientWorldContext clientWorld;
    private final TestServerContextImpl server;
    private final ClientGameTestContext context;

    TestServerConnectionImpl(TestClientWorldContext clientWorld, TestServerContextImpl server, ClientGameTestContext context) {
        this.clientWorld = clientWorld;
        this.server = server;
        this.context = context;
    }

    @Override
    public int waitForChunksDownload(int timeout) {
        return clientWorld.waitForChunksDownload(timeout);
    }

    @Override
    public int waitForChunksRender(boolean waitForDownload, int timeout) {
        return clientWorld.waitForChunksRender(waitForDownload, timeout);
    }

    @Override
    public void waitForClientboundPackets() {
        server.runOnServer(s -> ServerPlayNetworking.send(getServerPlayer(), GameTestSync.INSTANCE));
        try {
            context.waitFor(mc -> GameTestSync.receivedByClient);
        } finally {
            GameTestSync.receivedByClient = false;
        }
    }

    @Override
    public void waitForServerboundPackets() {
        context.runOnClient(mc -> ClientPlayNetworking.send(GameTestSync.INSTANCE));
        try {
            server.waitFor(s -> GameTestSync.receivedByServer);
        } finally {
            GameTestSync.receivedByServer = false;
        }
    }

    @Override
    public void waitForClientboundEntityUpdates(EntityType<?> entityType, EntityType<?>... moreEntityTypes) {
        int maxUpdateInterval = Math.max(0, entityType.updateInterval());
        for (EntityType<?> type : moreEntityTypes) {
            maxUpdateInterval = Math.max(maxUpdateInterval, type.updateInterval());
        }
        context.waitTicks(maxUpdateInterval);
        waitForClientboundPackets();
    }

    @Override
    public LocalPlayer getClientPlayer() {
        checkClientThread("getClientPlayer");
        return Objects.requireNonNull(Minecraft.getInstance().player, "Not in world!");
    }

    @Override
    public ServerPlayer getServerPlayer() {
        MinecraftServer server = checkServerThread("getServerPlayer");
        return Objects.requireNonNull(
                server.getPlayerList().getPlayer(Minecraft.getInstance().getGameProfile().getId()),
                "No corresponding player on server!");
    }

    @Override
    public ClientLevel getClientLevel() {
        checkClientThread("getClientLevel");
        return Objects.requireNonNull(Minecraft.getInstance().level, "Not in world!");
    }

    @Override
    public ServerLevel getServerLevel() {
        MinecraftServer server = checkServerThread("getServerLevel");
        ClientLevel clientLevel = Objects.requireNonNull(Minecraft.getInstance().level, "Not in world!");
        return Objects.requireNonNull(server.getLevel(clientLevel.dimension()), "No corresponding level on server!");
    }

    private static void checkClientThread(String method) {
        if (!Minecraft.getInstance().isSameThread()) {
            throw new IllegalStateException(method + " can only be called from the client thread");
        }
    }

    private static MinecraftServer checkServerThread(String method) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || !server.isSameThread()) {
            throw new IllegalStateException(method + " can only be called from the server thread");
        }
        return server;
    }
}
