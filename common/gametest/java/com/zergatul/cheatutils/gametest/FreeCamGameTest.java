package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.FreeCam;
import net.minecraft.world.phys.Vec3;

public class FreeCamGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            diagnostics.step("Enable FreeCam", () -> {
                world.getConnection().waitForChunksRender();
                context.waitFor(mc -> mc.player.onGround());
                // Keep the player in view as the camera rises.
                context.getInput().lookAt(0, 60);
                context.waitTick();
                diagnostics.log("Enabling FreeCam");
                context.runOnClient(mc -> FreeCam.INSTANCE.enable());
                context.waitFor(mc -> mc.gameRenderer.getMainCamera().isDetached()
                        && mc.gameRenderer.getMainCamera().getPosition().equals(FreeCam.INSTANCE.getPosition()));
            });

            diagnostics.step("Move the camera without moving the player", () -> {
                diagnostics.snapshot("before-movement");
                Vec3 player = context.computeOnClient(mc -> mc.player.position());
                double height = context.computeOnClient(mc -> mc.gameRenderer.getMainCamera().getPosition().y);
                context.getInput().holdKeyFor(options -> options.keyJump, 5);
                double rise = context.computeOnClient(mc -> mc.gameRenderer.getMainCamera().getPosition().y) - height;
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
        }

        diagnostics.step("Disconnect", () -> {
            if (context.computeOnClient(mc -> FreeCam.INSTANCE.isActive())) {
                throw new AssertionError("FreeCam remained active after disconnect");
            }
        });
    }
}