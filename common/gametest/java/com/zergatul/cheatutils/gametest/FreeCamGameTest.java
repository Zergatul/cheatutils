package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.mixins.CreativeModeInventoryScreenAccessor;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.FreeCam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class FreeCamGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        context.restoreAfterTest(FreeCam.INSTANCE.getSettings());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            diagnostics.step("Enable FreeCam", () -> {
                world.getConnection().waitForChunksRender();
                context.waitFor(mc -> mc.player.onGround());
                // Keep the player in view as the camera rises.
                context.getInput().lookAt(0, 60);
                context.waitTick();
                diagnostics.log("Enabling FreeCam");
                context.runOnClient(mc -> FreeCam.INSTANCE.enable());
                context.waitFor(mc -> mc.gameRenderer.mainCamera().isDetached()
                        && mc.gameRenderer.mainCamera().position().equals(FreeCam.INSTANCE.getPosition()));
            });

            diagnostics.step("Move the camera without moving the player", () -> {
                diagnostics.snapshot("before-movement");
                Vec3 player = context.computeOnClient(mc -> mc.player.position());
                double height = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position().y);
                context.getInput().holdKeyFor(options -> options.keyJump, 5);
                double rise = context.computeOnClient(mc -> mc.gameRenderer.mainCamera().position().y) - height;
                diagnostics.record("cameraRise", rise);
                diagnostics.snapshot("after-movement");
                // One frame per tick. Each frame adds acceleration * 0.05 to the speed, and moves the camera by speed * 0.05.
                double acceleration = context.computeOnClient(mc -> FreeCam.INSTANCE.getSettings().get().acceleration());
                double expected = acceleration * 0.05 * 0.05 * (1 + 2 + 3 + 4 + 5);
                if (Math.abs(rise - expected) > 1e-3) {
                    throw new AssertionError("Camera moved up by " + rise + ", expected " + expected);
                }
                if (!context.computeOnClient(mc -> mc.player.position().equals(player))) {
                    throw new AssertionError("Expected only the camera to move up");
                }
                diagnostics.screenshot("after-movement");
            });

            diagnostics.step("Show my name in the world, but not in the inventory", () -> {
                context.runOnClient(mc -> FreeCam.INSTANCE.getSettings().set(FreeCam.INSTANCE.getSettings().get().withShowMyName(true)));
                context.waitTick();
                context.runOnClient(mc -> {
                    if (mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1).nameTag == null) {
                        throw new AssertionError("Name should be visible in the world");
                    }
                });

                context.getInput().pressKey(options -> options.keyInventory);
                context.waitForScreen(InventoryScreen.class);
                context.runOnClient(FreeCamGameTest::checkNoNameInInventory);
                diagnostics.screenshot("survival-inventory");
                context.setScreen(() -> null);

                world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().setGameMode(GameType.CREATIVE));
                context.waitFor(mc -> mc.player.isCreative());
                context.getInput().pressKey(options -> options.keyInventory);
                context.waitForScreen(CreativeModeInventoryScreen.class);
                context.runOnClient(mc -> {
                    CreativeModeTab tab = CreativeModeTabs.allTabs().stream()
                            .filter(t -> t.getType() == CreativeModeTab.Type.INVENTORY)
                            .findFirst().orElseThrow();
                    ((CreativeModeInventoryScreenAccessor) mc.gui.screen()).selectTab_Test(tab);
                    checkNoNameInInventory(mc);
                });
                diagnostics.screenshot("creative-inventory");
                context.setScreen(() -> null);
            });
        }

        diagnostics.step("Disconnect", () -> {
            if (context.computeOnClient(mc -> FreeCam.INSTANCE.isActive())) {
                throw new AssertionError("FreeCam remained active after disconnect");
            }
        });
    }

    private static void checkNoNameInInventory(Minecraft mc) {
        GuiRenderState state = new GuiRenderState();
        GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(mc, state, 0, 0);
        mc.gui.screen().extractRenderStateWithTooltipAndSubtitles(graphics, 0, 0, 1);

        List<EntityRenderState> entities = new ArrayList<>();
        state.forEachPictureInPicture(picture -> {
            if (picture instanceof GuiEntityRenderState entity) {
                entities.add(entity.renderState());
            }
        });
        if (entities.size() != 1) {
            throw new AssertionError("Expected only the player, but found " + entities.size() + " entities");
        }
        if (entities.getFirst().nameTag != null) {
            throw new AssertionError("Name is visible in " + mc.gui.screen().getClass().getSimpleName());
        }
    }
}