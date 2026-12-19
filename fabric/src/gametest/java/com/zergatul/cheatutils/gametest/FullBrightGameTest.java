package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.FullBrightConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import com.zergatul.cheatutils.render.GlHelper;
import com.zergatul.cheatutils.render.gl.TextureUtils;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * At midnight Full Bright should brighten both the lightmap and the fog without adding a status effect.
 * Night vision scales the brightest fog channel to 1.
 */
public class FullBrightGameTest implements FabricClientGameTest {

    public static float maxFogChannel;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<FullBrightConfig> settings = FullBright.INSTANCE.getSettings();
        FullBrightConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("time set midnight");
            // the server syncs time once per second
            context.waitFor(mc -> mc.level.getDayTime() % 24000 == 18000, 100);
            context.getInput().lookAt(0, 0);
            context.waitTicks(5);

            diagnostics.step("full bright off", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(false)));
                context.waitTicks(5);
                int light = darkestLight(context);
                float fog = context.computeOnClient(mc -> maxFogChannel);
                diagnostics.record("off-light", light);
                diagnostics.record("off-fog", fog);
                check(light < 40, "lightmap texel " + light);
                check(fog < 0.5f, "fog channel " + fog);
            });

            diagnostics.step("full bright on", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(true)));
                context.waitTicks(5);
                int light = darkestLight(context);
                float fog = context.computeOnClient(mc -> maxFogChannel);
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
            int id = GlHelper.getGlTexture(mc.gameRenderer.lightTexture().getTextureView().texture()).glId();
            try (NativeImage image = NativeImage.read(new ByteArrayInputStream(TextureUtils.toPng(id)))) {
                int rgb = image.getPixel(0, 0);
                return Math.max(rgb & 0xFF, Math.max((rgb >> 8) & 0xFF, (rgb >> 16) & 0xFF));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}