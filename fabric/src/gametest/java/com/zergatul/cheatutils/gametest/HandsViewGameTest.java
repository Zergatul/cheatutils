package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.HandsViewConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestServerConnection;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.visuals.HandsView;
import net.minecraft.client.CloudStatus;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.IntPredicate;

/**
 * First person hand and item in the main hand while looking at the sky. Pixels are counted in the lower right part of
 * the screen, where the main hand is and the hotbar isn't: red pixels of a held redstone block, and pixels that are not
 * sky blue for the empty hand. Screenshots are kept for visual checks.
 */
public class HandsViewGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<HandsViewConfig> settings = HandsView.INSTANCE.getSettings();
        HandsViewConfig previous = settings.get();
        CloudStatus previousClouds = context.computeOnClient(mc -> mc.options.cloudStatus().get());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            context.runOnClient(mc -> mc.options.cloudStatus().set(CloudStatus.OFF));
            connection.waitForChunksRender();
            context.getInput().lookAt(0, -90);

            diagnostics.step("Item in hand is hidden and scaled", () -> {
                setMainHand(context, world, new ItemStack(Items.REDSTONE_BLOCK));
                // block faces are dark, red channel is mostly 20-100 with almost no green and blue
                IntPredicate red = color -> FastColor.ABGR32.red(color) >= 20 && FastColor.ABGR32.green(color) * 2 < FastColor.ABGR32.red(color) && FastColor.ABGR32.blue(color) * 2 < FastColor.ABGR32.red(color);

                settings.set(HandsViewConfig.defaults());
                int base = countPixels(context, diagnostics, "item-default", red);
                if (base < 300) {
                    throw new AssertionError("Item is not visible without Hands View: " + base);
                }

                settings.set(HandsViewConfig.defaults().withEnabled(true).withRenderItems(false));
                int hidden = countPixels(context, diagnostics, "item-hidden", red);
                if (hidden > 10) {
                    throw new AssertionError("Item is visible with Render Items off: " + hidden);
                }

                settings.set(HandsViewConfig.defaults().withEnabled(true).withItemsScale(new Vec3(1.5, 1.5, 1.5)));
                int scaled = countPixels(context, diagnostics, "item-scaled", red);
                if (scaled < base * 1.3) {
                    throw new AssertionError("Item is not larger with scale 1.5: base=%d, scaled=%d".formatted(base, scaled));
                }
            });

            diagnostics.step("Empty hand is hidden", () -> {
                setMainHand(context, world, ItemStack.EMPTY);
                settings.set(HandsViewConfig.defaults());
                int base = countNonSkyPixels(context, diagnostics, "arm-default");
                if (base < 300) {
                    throw new AssertionError("Arm is not visible without Hands View: " + base);
                }

                settings.set(HandsViewConfig.defaults().withEnabled(true).withRenderArms(false));
                int hidden = countNonSkyPixels(context, diagnostics, "arm-hidden");
                if (hidden > 10) {
                    throw new AssertionError("Arm is visible with Render Arms off: " + hidden);
                }
            });
        } finally {
            settings.set(previous);
            context.runOnClient(mc -> mc.options.cloudStatus().set(previousClouds));
        }
    }

    private static void setMainHand(ClientGameTestContext context, TestSingleplayerContext world, ItemStack stack) {
        TestServerConnection connection = world.getConnection();
        world.getServer().runOnServer(server -> connection.getServerPlayer().getInventory().setItem(
                connection.getServerPlayer().getInventory().selected, stack.copy()));
        context.waitFor(mc -> mc.player.getMainHandItem().getItem() == stack.getItem());
        // equip animation and hand sway after turning the camera
        context.waitTicks(20);
    }

    private static int countNonSkyPixels(ClientGameTestContext context, GameTestDiagnostics diagnostics, String name) {
        return countPixels(context, diagnostics, name, null);
    }

    /** @param predicate {@code null} to count pixels that are not sky */
    private static int countPixels(ClientGameTestContext context, GameTestDiagnostics diagnostics, String name, IntPredicate predicate) {
        context.waitTicks(2);
        Path path = context.takeScreenshot("HandsViewGameTest-" + name);
        try (InputStream stream = Files.newInputStream(path); NativeImage image = NativeImage.read(stream)) {
            int width = image.getWidth();
            int height = image.getHeight();
            // sky brightness changes towards the corners, but it is always clearly blue
            IntPredicate matches = predicate != null ? predicate : color ->
                    FastColor.ABGR32.blue(color) < FastColor.ABGR32.red(color) + 30 || FastColor.ABGR32.blue(color) < FastColor.ABGR32.green(color) + 20;
            int count = 0;
            for (int x = width * 3 / 4; x < width; x++) {
                for (int y = height * 2 / 5; y < height; y++) {
                    if (matches.test(image.getPixelRGBA(x, y))) {
                        count++;
                    }
                }
            }
            diagnostics.record(name, count);
            return count;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}