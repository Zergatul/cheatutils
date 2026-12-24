package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.controllers.SpeedCounterController;
import com.zergatul.cheatutils.controllers.TpsCounterController;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.scripting.Root;

/** Values available to scripts which are measured with the game clock. */
public class CountersGameTest implements ClientGameTest {

    private static final double WALKING_SPEED = 4.317; // blocks per second

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.waitFor(mc -> mc.player.onGround());

            diagnostics.step("script time", () -> {
                double start = context.computeOnClient(mc -> Root.time.getSeconds());
                context.waitTicks(20);
                check(diagnostics, "seconds", context.computeOnClient(mc -> Root.time.getSeconds()) - start, 1);
            });

            diagnostics.step("speed", () -> {
                context.getInput().lookAt(0, 0);
                context.getInput().holdKeyFor(options -> options.keyUp, 40);
                check(diagnostics, "speed", context.computeOnClient(mc -> SpeedCounterController.INSTANCE.getHorizontalSpeed()), WALKING_SPEED);
            });

            diagnostics.step("TPS", () -> {
                // it is the average of the last 20 time packets, one per second; the first ones are sent during login
                context.waitTicks(21 * 20);
                check(diagnostics, "tps", context.computeOnClient(mc -> TpsCounterController.INSTANCE.getTps()), 20);
            });
        }
    }

    private static void check(GameTestDiagnostics diagnostics, String name, double value, double expected) {
        diagnostics.record(name, value);
        if (!(Math.abs(value - expected) < 0.01)) {
            throw new AssertionError(name + ": " + value + ", expected " + expected);
        }
    }
}