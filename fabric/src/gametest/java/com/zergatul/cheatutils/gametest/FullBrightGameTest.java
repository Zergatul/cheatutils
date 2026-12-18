package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.FullBrightConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffects;

import java.lang.reflect.Field;

/**
 * Full Bright fakes night vision through three precise hooks: the {@code hasEffect} call in
 * {@code LightTexture.updateLightTexture}, the first {@code hasEffect} call in {@code FogRenderer.setupColor}
 * and {@code GameRenderer.getNightVisionScale}. At midnight the test compares the darkest lightmap texel
 * (no block light, no sky light) and the fog color with Full Bright off and on.
 * With night vision the fog color is scaled until its brightest channel reaches 1.
 */
public class FullBrightGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<FullBrightConfig> settings = FullBright.INSTANCE.getSettings();
        FullBrightConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            world.getServer().runCommand("time set midnight");
            // the server syncs time once per second
            context.waitFor(mc -> mc.level.getDayTime() % 24000 == 18000, 100);
            context.getInput().lookAt(0, 0);
            context.waitTicks(5);

            diagnostics.step("full bright off", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(false)));
                context.waitTicks(5);
                int light = darkestLight(context);
                float fog = maxFogChannel(context);
                diagnostics.record("off-light", light);
                diagnostics.record("off-fog", fog);
                check(light < 40, "lightmap texel " + light);
                check(fog < 0.5f, "fog channel " + fog);
            });

            diagnostics.step("full bright on", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(true)));
                context.waitTicks(5);
                int light = darkestLight(context);
                float fog = maxFogChannel(context);
                diagnostics.record("on-light", light);
                diagnostics.record("on-fog", fog);
                check(light > 150, "lightmap texel " + light);
                check(fog > 0.99f, "fog channel " + fog);
                // vanilla throws without the effect, callers check hasEffect first
                check(context.computeOnClient(mc -> GameRenderer.getNightVisionScale(mc.player, 0)) == 1, "night vision scale");
                check(context.computeOnClient(mc -> !mc.player.hasEffect(MobEffects.NIGHT_VISION)), "player got night vision effect");
            });
        } finally {
            context.runOnClient(mc -> settings.set(previous));
        }
    }

    // brightest channel of the lightmap texel for block light 0 and sky light 0
    private static int darkestLight(ClientGameTestContext context) {
        return context.computeOnClient(mc -> {
            NativeImage pixels = (NativeImage) read(LightTexture.class, "lightPixels", mc.gameRenderer.lightTexture());
            int abgr = pixels.getPixelRGBA(0, 0);
            return Math.max(abgr & 0xFF, Math.max((abgr >> 8) & 0xFF, (abgr >> 16) & 0xFF));
        });
    }

    private static float maxFogChannel(ClientGameTestContext context) {
        return context.computeOnClient(mc -> {
            float r = (float) read(FogRenderer.class, "fogRed", null);
            float g = (float) read(FogRenderer.class, "fogGreen", null);
            float b = (float) read(FogRenderer.class, "fogBlue", null);
            return Math.max(r, Math.max(g, b));
        });
    }

    private static Object read(Class<?> clazz, String name, Object instance) {
        try {
            Field field = clazz.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
