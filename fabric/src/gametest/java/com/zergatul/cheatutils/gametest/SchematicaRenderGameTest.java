package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.SchematicaConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.schematica.PlacingSettings;
import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import com.zergatul.cheatutils.modules.automation.schematica.formats.SchemaFile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Schematica renders missing blocks as part of the chunk mesh. One wall is in the section with the ground, another one
 * is in a section which has only air. Renderers skip such sections by default.
 * Checks average color at the screen center, so it works for both vanilla and Sodium chunk renderers.
 * Run it with Sodium added via fabric.addMods when changing Sodium mixins.
 */
public class SchematicaRenderGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        diagnostics.record("sodium", FabricLoader.getInstance().isModLoaded("sodium"));
        SettingHandle<SchematicaConfig> settings = Schematica.INSTANCE.getSettings();
        SchematicaConfig previous = settings.get();
        SchematicaConfig enabled = SchematicaConfig.defaults()
                .withEnabled(true)
                .withShadeBlocks(false)
                .withShowMissingBlockCubes(false);
        boolean hideGui = context.computeOnClient(mc -> mc.gui.hud.isHidden());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();

            BlockPos origin = context.computeOnClient(mc -> mc.player.blockPosition());
            BlockPos ground = origin.offset(-1, 0, 6);
            int airSectionY = SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(origin.getY()) + 1);
            BlockPos air = new BlockPos(origin.getX() - 1, airSectionY + 2, origin.getZ() + 10);

            diagnostics.step("Render nothing when disabled", () -> {
                context.runOnClient(mc -> {
                    if (!hideGui) {
                        mc.gui.hud.toggle();
                    }
                    place(ground, Blocks.EMERALD_BLOCK);
                    place(air, Blocks.REDSTONE_BLOCK);
                });
                context.waitTicks(20);
                if (isGreen(look(context, diagnostics, "disabled-ground", ground))) {
                    throw new AssertionError("Blocks should not be rendered when the module is disabled");
                }
                if (isRed(look(context, diagnostics, "disabled-air", air))) {
                    throw new AssertionError("Blocks in the air section should not be rendered when the module is disabled");
                }
            });

            diagnostics.step("Render blocks", () -> {
                settings.set(enabled);
                assertRendered(context, diagnostics, "enabled", ground, air);
            });

            diagnostics.step("Render blocks after renderer reload", () -> {
                context.runOnClient(mc -> mc.levelExtractor.allChanged());
                connection.waitForChunksRender();
                assertRendered(context, diagnostics, "reloaded", ground, air);
            });

            diagnostics.step("Shade blocks", () -> {
                Color plain = look(context, diagnostics, "plain", air);
                settings.set(enabled.withShadeBlocks(true));
                context.runOnClient(mc -> mc.levelExtractor.allChanged());
                connection.waitForChunksRender();
                context.waitTicks(20);
                Color shaded = look(context, diagnostics, "shaded", air);
                if (shaded.red() >= plain.red() * 0.95) {
                    throw new AssertionError("Shaded blocks should be darker: " + plain + " -> " + shaded);
                }
            });

            diagnostics.step("Hide blocks", () -> {
                settings.set(enabled.withEnabled(false));
                context.waitTicks(20);
                if (isGreen(look(context, diagnostics, "hidden-ground", ground)) || isRed(look(context, diagnostics, "hidden-air", air))) {
                    throw new AssertionError("Blocks should disappear when the module is disabled");
                }
            });
        } finally {
            settings.set(previous);
            context.runOnClient(mc -> {
                Schematica.INSTANCE.clear();
                if (mc.gui.hud.isHidden() != hideGui) {
                    mc.gui.hud.toggle();
                }
            });
            context.waitTick();
        }
    }

    private static void assertRendered(ClientGameTestContext context, GameTestDiagnostics diagnostics, String name, BlockPos ground, BlockPos air) {
        context.waitTicks(20);
        Color groundColor = look(context, diagnostics, name + "-ground", ground);
        if (!isGreen(groundColor)) {
            throw new AssertionError("Emerald wall is not rendered: " + groundColor);
        }
        Color airColor = look(context, diagnostics, name + "-air", air);
        if (!isRed(airColor)) {
            throw new AssertionError("Redstone wall in the air section is not rendered: " + airColor);
        }
    }

    private static Color look(ClientGameTestContext context, GameTestDiagnostics diagnostics, String name, BlockPos wall) {
        context.getInput().lookAt(wall.offset(1, 1, 0));
        context.waitTicks(5);
        Path path = context.takeScreenshot("SchematicaRenderGameTest-" + name);
        try (InputStream stream = Files.newInputStream(path); NativeImage image = NativeImage.read(stream)) {
            Color color = average(image);
            diagnostics.record(name, color.toString());
            return color;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Color average(NativeImage image) {
        final int radius = 10;
        int red = 0;
        int green = 0;
        int blue = 0;
        int count = 0;
        for (int x = image.getWidth() / 2 - radius; x <= image.getWidth() / 2 + radius; x++) {
            for (int y = image.getHeight() / 2 - radius; y <= image.getHeight() / 2 + radius; y++) {
                int pixel = image.getPixel(x, y); // ARGB
                red += (pixel >> 16) & 0xFF;
                green += (pixel >> 8) & 0xFF;
                blue += pixel & 0xFF;
                count++;
            }
        }
        return new Color(red / count, green / count, blue / count);
    }

    private static boolean isRed(Color color) {
        return color.red() > 2 * color.green() && color.red() > 2 * color.blue();
    }

    private static boolean isGreen(Color color) {
        return color.green() > 1.3 * color.red() && color.green() > 1.3 * color.blue();
    }

    private static void place(BlockPos pos, Block block) {
        PlacingSettings placing = new PlacingSettings();
        placing.x = pos.getX();
        placing.y = pos.getY();
        placing.z = pos.getZ();
        placing.transforms = new String[0];
        Schematica.INSTANCE.place(new Wall(block.defaultBlockState()), block.getDescriptionId(), placing);
    }

    private record Color(int red, int green, int blue) {}

    private record Wall(BlockState state) implements SchemaFile {

        @Override
        public int getWidth() {
            return 3;
        }

        @Override
        public int getHeight() {
            return 3;
        }

        @Override
        public int getLength() {
            return 1;
        }

        @Override
        public BlockState getBlockState(int x, int y, int z) {
            return state;
        }

        @Override
        public int[] getSummary() {
            return new int[] { 0, 9 };
        }

        @Override
        public BlockState[] getPalette() {
            return new BlockState[] { Blocks.AIR.defaultBlockState(), state };
        }

        @Override
        public String[] getRawPalette() {
            return new String[] { "air", state.toString() };
        }
    }
}