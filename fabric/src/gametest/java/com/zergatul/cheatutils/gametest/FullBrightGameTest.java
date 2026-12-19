package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.FullBrightConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;

/**
 * At midnight Full Bright should brighten both the lightmap and the fog without adding a status effect.
 * Night vision scales the brightest fog channel to 1.
 */
public class FullBrightGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<FullBrightConfig> settings = FullBright.INSTANCE.getSettings();
        FullBrightConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("time set midnight");
            // the server syncs time once per second
            context.waitFor(mc -> mc.level.getDefaultClockTime() % 24000 == 18000, 100);
            context.getInput().lookAt(0, 0);
            context.waitTicks(5);

            diagnostics.step("full bright off", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(false)));
                context.waitTicks(5);
                float light = nightVisionIntensity(context);
                float fog = maxFogChannel(context);
                diagnostics.record("off-light", light);
                diagnostics.record("off-fog", fog);
                check(light == 0, "lightmap night vision intensity " + light);
                check(fog < 0.5f, "fog channel " + fog);
            });

            diagnostics.step("full bright on", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(true)));
                context.waitTicks(5);
                float light = nightVisionIntensity(context);
                float fog = maxFogChannel(context);
                diagnostics.record("on-light", light);
                diagnostics.record("on-fog", fog);
                check(light == 1, "lightmap night vision intensity " + light);
                check(fog > 0.99f, "fog channel " + fog);
                // vanilla throws without the effect, callers check hasEffect first
                check(context.computeOnClient(mc -> GameRenderer.nightVisionScale(mc.player, 0)) == 1, "night vision scale");
                check(context.computeOnClient(mc -> !mc.player.hasEffect(MobEffects.NIGHT_VISION)), "player got night vision effect");
            });
        } finally {
            context.runOnClient(mc -> settings.set(previous));
        }
    }

    private static float nightVisionIntensity(ClientGameTestContext context) {
        return context.computeOnClient(mc -> mc.gameRenderer.gameRenderState().lightmapRenderState.nightVisionEffectIntensity);
    }

    private static float maxFogChannel(ClientGameTestContext context) {
        return context.computeOnClient(mc -> {
            var color = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.fogData.color;
            return Math.max(color.x, Math.max(color.y, color.z));
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}