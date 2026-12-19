package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.ChatUtilitiesConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.utilities.ChatUtilities;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

/** Enter sends the message. With "Don't close chat on Enter" the chat stays open, unless the input is empty. */
public class ChatUtilitiesGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<ChatUtilitiesConfig> settings = ChatUtilities.INSTANCE.getSettings();
        ChatUtilitiesConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();

            diagnostics.step("Chat closes by default", () -> {
                settings.set(ChatUtilitiesConfig.defaults());
                openChat(context);
                send(context, "first");
                context.waitFor(mc -> mc.gui.screen() == null);
                assertSent(context, "first");
            });

            diagnostics.step("Chat stays open", () -> {
                settings.set(ChatUtilitiesConfig.defaults().withDontCloseChatOnEnter(true));
                openChat(context);
                for (String message : new String[] { "second", "third" }) {
                    send(context, message);
                    context.waitTick();
                    assertSent(context, message);
                    String input = getInput(context);
                    if (!input.isEmpty()) {
                        throw new AssertionError("Input isn't cleared: " + input);
                    }
                }
            });

            diagnostics.step("Up arrow returns the last sent message", () -> {
                context.getInput().pressKey(InputConstants.KEY_UP);
                context.waitTick();
                String input = getInput(context);
                if (!input.equals("third")) {
                    throw new AssertionError("Unexpected message from history: " + input);
                }
                context.getInput().pressKey(InputConstants.KEY_DOWN);
                context.waitTick();
            });

            diagnostics.step("Enter closes chat when the input is empty", () -> {
                context.getInput().pressKey(InputConstants.KEY_RETURN);
                context.waitFor(mc -> mc.gui.screen() == null);
            });
        } finally {
            settings.set(previous);
        }
    }

    private static void openChat(ClientGameTestContext context) {
        context.getInput().pressKey(options -> options.keyChat);
        context.waitForScreen(ChatScreen.class);
        context.waitTick();
    }

    private static void send(ClientGameTestContext context, String message) {
        context.getInput().typeChars(message);
        context.getInput().pressKey(InputConstants.KEY_RETURN);
    }

    private static void assertSent(ClientGameTestContext context, String message) {
        String last = context.computeOnClient(mc -> mc.gui.hud.getChat().getRecentChat().getLast());
        if (!last.equals(message)) {
            throw new AssertionError("Last sent message is " + last + " instead of " + message);
        }
    }

    private static String getInput(ClientGameTestContext context) {
        return context.computeOnClient(mc -> {
            if (!(mc.gui.screen() instanceof ChatScreen screen)) {
                throw new AssertionError("Chat is closed");
            }
            return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().getValue();
        });
    }
}