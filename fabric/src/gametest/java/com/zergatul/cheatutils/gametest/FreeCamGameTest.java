package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.FreeCam;
import net.minecraft.world.phys.Vec3;

public class FreeCamGameTest implements FabricClientGameTest {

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
                // FreeCam integrates real frame time, so the exact displacement varies.
                if (rise <= 0 || !context.computeOnClient(mc -> mc.player.position().equals(player))) {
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