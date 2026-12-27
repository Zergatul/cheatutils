package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.InvMoveConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.InvMove;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyModifier;

/**
 * Inv Move ignores Forge key modifiers and conflict contexts, but only in container screens.
 * Forge never resets a key mapping like Ctrl+G if Ctrl is released before G, it relies on the modifier check instead.
 */
public class InvMoveKeyModifierGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<InvMoveConfig> settings = InvMove.INSTANCE.getSettings();
        context.restoreAfterTest(settings);

        InputConstants.Key control = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LCONTROL);
        InputConstants.Key key = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_G);
        KeyMapping mapping = context.computeOnClient(mc -> mc.options.keyUp);
        KeyModifier originalModifier = mapping.getKeyModifier();
        InputConstants.Key originalKey = mapping.getKey();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc -> mapping.setKeyModifierAndCode(KeyModifier.CONTROL, key));
            for (boolean enabled : new boolean[] { false, true }) {
                diagnostics.step("Release modifier before key, enabled=" + enabled, () -> {
                    settings.set(settings.get().withEnabled(enabled));
                    context.getInput().holdKey(control);
                    context.getInput().holdKey(key);
                    context.waitTicks(2);
                    check(context.computeOnClient(mc -> mapping.isDown()), "Key should be down");

                    context.getInput().releaseKey(control);
                    context.getInput().releaseKey(key);
                    context.waitTicks(2);
                    check(context.computeOnClient(mc -> !mapping.isDown()), "Key is stuck");
                });
            }
        } finally {
            context.runOnClient(mc -> mapping.setKeyModifierAndCode(originalModifier, originalKey));
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
