package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.ChatUtilitiesConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.utilities.ChatUtilities;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Enter sends the message. With "Don't close chat on Enter" the chat stays open, unless the input is empty. */
public class ChatUtilitiesGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<ChatUtilitiesConfig> settings = ChatUtilities.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();

            diagnostics.step("Chat closes by default", () -> {
                settings.set(ChatUtilitiesConfig.defaults());
                openChat(context);
                send(context, "first");
                context.waitFor(mc -> mc.screen == null);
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
                context.getInput().pressKey(GLFW.GLFW_KEY_UP);
                context.waitTick();
                String input = getInput(context);
                if (!input.equals("third")) {
                    throw new AssertionError("Unexpected message from history: " + input);
                }
                context.getInput().pressKey(GLFW.GLFW_KEY_DOWN);
                context.waitTick();
            });

            diagnostics.step("Enter closes chat when the input is empty", () -> {
                context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
                context.waitFor(mc -> mc.screen == null);
            });
        }
    }

    private static void openChat(ClientGameTestContext context) {
        context.getInput().pressKey(options -> options.keyChat);
        context.waitForScreen(ChatScreen.class);
        context.waitTick();
    }

    private static void send(ClientGameTestContext context, String message) {
        context.getInput().typeChars(message);
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
    }

    private static void assertSent(ClientGameTestContext context, String message) {
        String last = context.computeOnClient(mc -> {
            List<String> recent = mc.gui.getChat().getRecentChat();
            return recent.get(recent.size() - 1);
        });
        if (!last.equals(message)) {
            throw new AssertionError("Last sent message is " + last + " instead of " + message);
        }
    }

    private static String getInput(ClientGameTestContext context) {
        return context.computeOnClient(mc -> {
            if (!(mc.screen instanceof ChatScreen screen)) {
                throw new AssertionError("Chat is closed");
            }
            return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().getValue();
        });
    }
}