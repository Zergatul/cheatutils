package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.InvMoveConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.InvMove;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Inv Move depends on several precise hooks: the key handler tail inject, the screen check in {@code Minecraft.tick},
 * the key store/restore around {@code KeyMapping.releaseAll()} in {@code setScreen},
 * and on 1.21.1 the {@code AbstractContainerScreen.keyPressed} result for unhandled keys.
 * Test input goes through {@code KeyboardHandler.keyPress}, so all of them are exercised.
 * Forge and NeoForge use their own key handler and key mapping mixins, which this test doesn't cover.
 */
public class InvMoveGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<InvMoveConfig> settings = InvMove.INSTANCE.getSettings();
        InvMoveConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            run(context, diagnostics, world, settings);
        } finally {
            context.runOnClient(mc -> settings.set(previous));
        }
    }

    private void run(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, SettingHandle<InvMoveConfig> settings) {
        context.getInput().lookAt(0, 0);
        // keep the cursor away from inventory slots
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(5);

        for (boolean enabled : new boolean[] { false, true }) {
            diagnostics.step("walk with inventory open, enabled=" + enabled, () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(enabled)));
                context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
                context.waitFor(mc -> mc.screen instanceof InventoryScreen);
                Vec3 before = serverPos(world);
                context.getInput().holdKeyFor(options -> options.keyUp, 20);
                world.getConnection().waitForServerboundPackets();
                double moved = serverPos(world).z - before.z;
                diagnostics.record("moved-" + enabled, moved);
                check(enabled ? moved > 2 : Math.abs(moved) < 0.01, "moved " + moved);
            });
        }

        diagnostics.step("container keys stay in the screen", () -> {
            context.runOnClient(mc -> mc.player.getInventory().selected = 0);
            context.getInput().pressKey(options -> options.keyHotbarSlots[2]);
            context.waitTicks(3);
            int selected = context.computeOnClient(mc -> mc.player.getInventory().selected);
            diagnostics.record("selectedAfterHotbarKey", selected);
            check(selected == 0, "hotbar key changed the selected slot to " + selected);
        });

        diagnostics.step("held keys survive opening the screen", () -> {
            context.setScreen(() -> null);
            context.waitFor(mc -> mc.screen == null);
            context.getInput().holdKey(options -> options.keyUp);
            context.waitTicks(5);
            context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
            context.waitTicks(10);
            boolean downInScreen = context.computeOnClient(mc -> mc.options.keyUp.isDown());
            Vec3 before = serverPos(world);
            context.waitTicks(10);
            world.getConnection().waitForServerboundPackets();
            double moved = serverPos(world).z - before.z;
            context.getInput().releaseKey(options -> options.keyUp);
            context.waitTicks(2);
            boolean downAfterRelease = context.computeOnClient(mc -> mc.options.keyUp.isDown());

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("downInScreen", downInScreen);
            m.put("moved", moved);
            m.put("downAfterRelease", downAfterRelease);
            diagnostics.record("heldKeys", m);
            check(downInScreen && moved > 1 && !downAfterRelease, "held keys " + m);
        });

        diagnostics.step("inventory key closes the screen", () -> {
            context.getInput().pressKey(options -> options.keyInventory);
            context.waitTicks(5);
            check(context.computeOnClient(mc -> mc.screen == null), "inventory should close");
        });
    }

    private static Vec3 serverPos(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).position());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
