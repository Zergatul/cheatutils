package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.visuals.Zoom;

/** Zoom animation depends only on the time, one tick is always 50 ms. */
public class ZoomGameTest implements ClientGameTest {

    private static final double FOV = 35;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.waitFor(mc -> mc.player.onGround());
            double original = context.computeOnClient(mc -> mc.options.fov().get());
            // half of the animation is in the middle between magnifications, not between angles
            double middle = toFov((toMagnification(original) + toMagnification(FOV)) / 2);

            diagnostics.step("zoom in", () -> {
                context.runOnClient(mc -> Zoom.INSTANCE.startZooming(FOV, 1));
                context.waitTicks(10);
                checkFactor(context, middle / original);
                context.waitTicks(10);
                checkFactor(context, FOV / original);
                diagnostics.screenshot("zoomed");
            });

            diagnostics.step("zoom out", () -> {
                context.runOnClient(mc -> Zoom.INSTANCE.stopZooming());
                context.waitTicks(10);
                checkFactor(context, middle / original);
                context.waitTicks(9);
                check(isActive(context), "zoom ended too early");
                context.waitTick();
                check(!isActive(context), "zoom should end after 1 second");
            });

            diagnostics.step("interrupted zoom takes the same time to return", () -> {
                context.runOnClient(mc -> Zoom.INSTANCE.startZooming(FOV, 1));
                context.waitTicks(5);
                context.runOnClient(mc -> Zoom.INSTANCE.stopZooming());
                context.waitTicks(4);
                check(isActive(context), "zoom ended too early");
                context.waitTick();
                check(!isActive(context), "zoom should end after 5 ticks");
            });
        } finally {
            context.runOnClient(mc -> Zoom.INSTANCE.stopZooming());
        }
    }

    private static boolean isActive(ClientGameTestContext context) {
        return context.computeOnClient(mc -> Zoom.INSTANCE.isActive());
    }

    private static void checkFactor(ClientGameTestContext context, double expected) {
        double factor = context.computeOnClient(mc -> Zoom.INSTANCE.getFovFactor());
        check(Math.abs(factor - expected) < 1e-4, "FOV factor " + factor + ", expected " + expected);
    }

    private static double toMagnification(double fov) {
        return 1 / Math.tan(Math.toRadians(fov / 2));
    }

    private static double toFov(double magnification) {
        return Math.toDegrees(2 * Math.atan(1 / magnification));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}