package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestServerConnection;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

import java.util.Optional;
import java.util.UUID;

/**
 * Privacy protections against a malicious server, each in its own world because the client disconnects:
 * a resource pack URL with a loopback host, a sign that asks the client to resolve a translation key,
 * and the resource pack prompt listing the pack URL.
 */
public class PrivacyGameTest implements FabricClientGameTest {

    private static final String DISCONNECT_TITLE = "Privacy Module Protection";

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<PrivacyConfig> settings = Privacy.INSTANCE.getSettings();
        PrivacyConfig previous = settings.get();
        try {
            settings.set(PrivacyConfig.defaults());
            TestSingleplayerContext world1 = context.worldBuilder().create();
            try {
                TestSingleplayerContext world = world1;
                TestServerConnection connection = world.getConnection();
                connection.waitForChunksRender();
                diagnostics.step("Disconnect on loopback resource pack URL", () -> {
                    world.getServer().runOnServer(server -> connection.getServerPlayer().connection.send(new ClientboundResourcePackPushPacket(
                            UUID.randomUUID(), "http://127.0.0.1:1/pack.zip", "", false, Optional.empty())));
                    waitForPrivacyDisconnect(context, diagnostics, "loopback host");
                });
            } finally {
                close(context, world1);
            }

            TestSingleplayerContext world2 = context.worldBuilder().create();
            try {
                TestSingleplayerContext world = world2;
                TestServerConnection connection = world.getConnection();
                connection.waitForChunksRender();
                diagnostics.step("Disconnect on translatable sign text", () -> {
                    BlockPos pos = world.getServer().computeOnServer(server -> {
                        ServerLevel level = connection.getServerLevel();
                        BlockPos signPos = connection.getServerPlayer().blockPosition().south(2);
                        level.setBlock(signPos, Blocks.OAK_SIGN.defaultBlockState(), Block.UPDATE_ALL);
                        SignBlockEntity sign = (SignBlockEntity) level.getBlockEntity(signPos);
                        sign.setText(new SignText().setMessage(0, Component.translatable("key.jump")), true);
                        return signPos;
                    });
                    context.waitFor(mc -> mc.level.getBlockEntity(pos) instanceof SignBlockEntity sign
                            && !sign.getFrontText().getMessage(0, false).getString().isEmpty());
                    world.getServer().runOnServer(server -> connection.getServerPlayer().connection.send(new ClientboundOpenSignEditorPacket(pos, true)));
                    waitForPrivacyDisconnect(context, diagnostics, "key.jump");
                });
            } finally {
                close(context, world2);
            }

            settings.set(PrivacyConfig.defaults().withDisconnectOnMaliciousResourcePackBehavior(false));
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                TestServerConnection connection = world.getConnection();
                connection.waitForChunksRender();
                diagnostics.step("Show resource pack URL in prompt", () -> {
                    String url = "https://example.com/cheatutils-test-pack.zip";
                    world.getServer().runOnServer(server -> connection.getServerPlayer().connection.send(new ClientboundResourcePackPushPacket(
                            UUID.randomUUID(), url, "", false, Optional.empty())));
                    context.waitFor(mc -> mc.screen instanceof ConfirmScreen);
                    String message = context.computeOnClient(mc -> mc.screen.getNarrationMessage().getString());
                    diagnostics.record("prompt", message);
                    if (!message.contains(url)) {
                        throw new AssertionError("Prompt doesn't show the URL: " + message);
                    }
                    diagnostics.screenshot("prompt");
                    context.runOnClient(mc -> mc.screen.onClose());
                    context.waitFor(mc -> !(mc.screen instanceof ConfirmScreen));
                });
            }
        } finally {
            settings.set(previous);
        }
    }

    /** {@link TestSingleplayerContext#close()} throws if the server already disconnected the client. */
    private static void close(ClientGameTestContext context, TestSingleplayerContext world) {
        if (context.computeOnClient(mc -> mc.level != null)) {
            world.close();
            return;
        }

        context.waitFor(mc -> !ThreadingImpl.isServerRunning && mc.level == null);
        context.waitTicks(2);
        context.setScreen(TitleScreen::new);
    }

    private static void waitForPrivacyDisconnect(ClientGameTestContext context, GameTestDiagnostics diagnostics, String expected) {
        context.waitFor(mc -> mc.screen instanceof DisconnectedScreen);
        String message = context.computeOnClient(mc -> mc.screen.getNarrationMessage().getString());
        diagnostics.record("disconnect", message);
        if (!message.contains(DISCONNECT_TITLE) || !message.contains(expected)) {
            throw new AssertionError("Unexpected disconnect message: " + message);
        }
    }
}
