package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.gametest.mixins.PackConfirmScreenAccessor;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import com.zergatul.cheatutils.modules.utilities.privacy.ResourcePackConnection;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

import java.io.IOException;
import java.net.Proxy;
import java.util.Optional;
import java.util.UUID;

/**
 * Privacy protections against a malicious server, each in its own world because the client disconnects:
 * a resource pack URL with a loopback host, sign and anvil text,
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
            TestSingleplayerContext packWorld = context.worldBuilder().create();
            try {
                TestServerConnection connection = packWorld.getConnection();
                connection.waitForChunksRender();
                diagnostics.step("Disconnect on loopback resource pack URL", () -> {
                    packWorld.getServer().runOnServer(server -> connection.getServerPlayer().connection.send(new ClientboundResourcePackPushPacket(
                            UUID.randomUUID(), "http://127.0.0.1:1/pack.zip", "", false, Optional.empty())));
                    waitForPrivacyDisconnect(context, diagnostics, "loopback host");
                });
            } finally {
                close(context, packWorld);
            }

            testSign(context, diagnostics, false);
            testSign(context, diagnostics, true);

            TestSingleplayerContext anvilWorld = context.worldBuilder().create();
            try {
                anvilWorld.getConnection().waitForChunksRender();
                diagnostics.step("Allow ordinary anvil names and block a nested keybind in a custom name", () -> {
                    context.runOnClient(mc -> {
                        var inventory = mc.player.getInventory();
                        AnvilMenu menu = new AnvilMenu(1, inventory);
                        mc.gui.setScreen(new AnvilScreen(menu, inventory, Component.empty()));
                        menu.setItem(0, 1, new ItemStack(Items.STONE));
                        ItemStack named = new ItemStack(Items.STONE);
                        named.set(DataComponents.CUSTOM_NAME, Component.literal("Stone"));
                        menu.setItem(0, 2, named);
                        if (!mc.getConnection().getConnection().isConnected()) {
                            throw new AssertionError("Disconnected on a normal anvil name");
                        }
                    });
                    try (var recording = diagnostics.startPacketRecording()) {
                        context.runOnClient(mc -> {
                            ItemStack stack = new ItemStack(Items.STONE);
                            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Name ").append(Component.keybind("key.sneak")));
                            ((AnvilScreen) mc.gui.screen()).getMenu().setItem(0, 3, stack);
                        });
                        waitForPrivacyDisconnect(context, diagnostics, "key.sneak");
                    }
                });
            } finally {
                close(context, anvilWorld);
            }

            TestSingleplayerContext world = context.worldBuilder().create();
            try {
                TestServerConnection connection = world.getConnection();
                connection.waitForChunksRender();
                diagnostics.step("Prompt before resolving a hostname and block loopback on acceptance", () -> {
                    String url = "http://localhost:1/cheatutils-test-pack.zip";
                    world.getServer().runOnServer(server -> connection.getServerPlayer().connection.send(new ClientboundResourcePackPushPacket(
                            UUID.randomUUID(), url, "", false, Optional.empty())));
                    context.waitFor(mc -> mc.gui.screen() instanceof ConfirmScreen);
                    String message = context.computeOnClient(mc -> mc.gui.screen().getNarrationMessage().getString());
                    diagnostics.record("prompt", message);
                    if (!message.contains(url)) {
                        throw new AssertionError("Prompt doesn't show the URL: " + message);
                    }
                    // Opening the connection object does not connect to the network.
                    var pendingUrl = context.computeOnClient(mc ->
                            ((PackConfirmScreenAccessor) mc.gui.screen()).getRequests_Test().getFirst().url());
                    try {
                        if (!(pendingUrl.openConnection(Proxy.NO_PROXY) instanceof ResourcePackConnection)) {
                            throw new AssertionError("Pending pack lost download protection");
                        }
                    } catch (IOException e) {
                        throw new AssertionError(e);
                    }
                    diagnostics.screenshot("prompt");
                    context.clickScreenButton("gui.yes");
                    waitForPrivacyDisconnect(context, diagnostics, "loopback host");
                });
            } finally {
                close(context, world);
            }
        } finally {
            settings.set(previous);
        }
    }

    private static void testSign(ClientGameTestContext context, GameTestDiagnostics diagnostics, boolean filtered) {
        TestSingleplayerContext world = context.worldBuilder().create();
        try {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Disconnect on " + (filtered ? "filtered" : "raw") + " translatable sign text", () -> {
                BlockPos pos = world.getServer().computeOnServer(server -> {
                    ServerLevel level = connection.getServerLevel();
                    BlockPos signPos = connection.getServerPlayer().blockPosition().south(2);
                    level.setBlock(signPos, Blocks.OAK_SIGN.defaultBlockState(), Block.UPDATE_ALL);
                    SignBlockEntity sign = (SignBlockEntity) level.getBlockEntity(signPos);
                    Component key = Component.translatable("key.jump");
                    Component rawLine = filtered ? Component.empty() : key;
                    Component filteredLine = filtered ? key : Component.empty();
                    sign.setText(SignText.EMPTY.asMutable().setLine(0, rawLine, filteredLine).asImmutable(), SignTextSlot.FRONT);
                    return signPos;
                });
                context.waitFor(mc -> mc.level.getBlockEntity(pos) instanceof SignBlockEntity sign
                        && !sign.getText(SignTextSlot.FRONT).getMessages(filtered).get(0).getString().isEmpty());
                world.getServer().runOnServer(server -> connection.getServerPlayer().connection.send(new ClientboundOpenSignEditorPacket(pos, SignTextSlot.FRONT)));
                waitForPrivacyDisconnect(context, diagnostics, "key.jump");
            });
        } finally {
            close(context, world);
        }
    }

    /** The server may have already disconnected the client before cleanup. */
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
        context.waitFor(mc -> mc.gui.screen() instanceof DisconnectedScreen);
        String message = context.computeOnClient(mc -> mc.gui.screen().getNarrationMessage().getString());
        diagnostics.record("disconnect", message);
        if (!message.contains(DISCONNECT_TITLE) || !message.contains(expected)) {
            throw new AssertionError("Unexpected disconnect message: " + message);
        }
    }
}