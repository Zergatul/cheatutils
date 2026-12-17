package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.GlStateManager;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.*;
import com.zergatul.cheatutils.controllers.ChunkOverlayController;
import com.zergatul.cheatutils.chunkoverlays.ExplorationMiniMapChunkOverlay;
import com.zergatul.cheatutils.font.StylizedText;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.mixins.common.accessors.AbstractContainerScreenAccessor;
import com.zergatul.cheatutils.modules.esp.LightLevel;
import com.zergatul.cheatutils.modules.scripting.StatusOverlay;
import com.zergatul.cheatutils.render.gl.TextureUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL33;

import java.awt.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 1.21.1 only. CheatUtils renderers change GL state with raw GL calls, while vanilla 1.21.1 caches it in GlStateManager.
 * GlStateGuard restores the state after the render events, so the caches keep matching GL.
 * The test enables the renderers that run in these events and compares the caches with GL after each scene.
 * It also checks that no sampler object stays bound, since vanilla 1.21.1 relies on texture parameters.
 * It also scrambles GL state inside the guarded events, with raw GL calls and GlStateManager calls.
 * <p>
 * Inspect the screenshots:
 * <ul>
 *     <li>{@code world}: light level numbers and tracers on the ground, a yellow outline and tracer on the chest,
 *     a white outline and tracer on the zombie with its title (name, HP, sword and helmet with "Pr4"),
 *     a magenta overlay and green outline on the cow, the cyan "Test Marker", two status overlay lines at the bottom right.</li>
 *     <li>{@code world-scrambled}: identical to {@code world}.</li>
 *     <li>{@code minimap}: the exploration minimap over the entity title and marker, the HUD and the status overlay still visible.</li>
 *     <li>{@code chest}: the container summary to the right of the chest screen.</li>
 *     <li>{@code shulker-tooltip}: the shulker box contents (5 diamonds, 2 golden apples) over the chest screen.</li>
 * </ul>
 * The last step exports the blocks atlas with {@code TextureUtils} and checks that it restores the pixel pack state.
 */
public class GlStateGuardGameTest implements FabricClientGameTest {

    private static volatile boolean scramble;
    private static boolean handlersRegistered;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);

        // Scrambles GL state inside guarded events, with raw GL calls and GlStateManager calls
        if (!handlersRegistered) {
            registerScrambleHandlers();
            handlersRegistered = true;
        }

        Config config = context.computeOnClient(mc -> ConfigStore.instance.getConfig());
        Settings previous = context.computeOnClient(mc -> new Settings(config));
        EntityEspConfig zombie = EntityEspConfig.createDefault(Zombie.class);
        EntityEspConfig cow = EntityEspConfig.createDefault(Cow.class);
        BlockEspConfig chest = BlockEspConfig.createDefault(ImmutableList.from(Blocks.CHEST));
        WorldMarkersConfig.Entry marker = new WorldMarkersConfig.Entry();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            runInWorld(context, diagnostics, world, config, zombie, cow, chest, marker);
        } finally {
            context.runOnClient(mc -> previous.restore(config, zombie, cow, chest, marker));
        }
    }

    private static void registerScrambleHandlers() {
        Events.AfterRenderWorld.add(event -> {
            if (scramble) {
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDepthMask(false);
                GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
                GlStateManager._enableBlend();
            }
        });
        Events.PreRenderGui.add(event -> {
            if (scramble) {
                GlStateManager._disableCull();
                GL11.glEnable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL13.glActiveTexture(GL13.GL_TEXTURE2);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            }
        });
        Events.PostRenderGui.add(event -> {
            if (scramble) {
                GL11.glDisable(GL11.GL_CULL_FACE);
                GlStateManager._activeTexture(GL13.GL_TEXTURE1);
                GlStateManager._bindTexture(0);
                GL11.glEnable(GL11.GL_BLEND);
                GlStateManager._depthMask(false);
            }
        });
    }

    private static void runInWorld(
            ClientGameTestContext context,
            GameTestDiagnostics diagnostics,
            TestSingleplayerContext world,
            Config config,
            EntityEspConfig zombie,
            EntityEspConfig cow,
            BlockEspConfig chest,
            WorldMarkersConfig.Entry marker
    ) {
        world.getClientWorld().waitForChunksRender();

        BlockPos playerPos = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).blockPosition());
        BlockPos chestPos = playerPos.offset(1, 0, 3);
        BlockPos zombiePos = playerPos.offset(-2, 0, 6);
        BlockPos cowPos = playerPos.offset(3, 0, 7);
        diagnostics.record("playerPos", playerPos);

        diagnostics.step("setup fixtures", () -> {
            world.getServer().runCommand(String.format(
                    "setblock %d %d %d minecraft:chest{Items:[" +
                            "{Slot:0b,id:\"minecraft:shulker_box\",count:1,components:{\"minecraft:container\":[" +
                            "{slot:0,item:{id:\"minecraft:diamond\",count:5}},{slot:4,item:{id:\"minecraft:golden_apple\",count:2}}]}}," +
                            "{Slot:1b,id:\"minecraft:diamond\",count:64},{Slot:2b,id:\"minecraft:diamond\",count:7}," +
                            "{Slot:5b,id:\"minecraft:oak_log\",count:32},{Slot:9b,id:\"minecraft:torch\",count:16}]}",
                    chestPos.getX(), chestPos.getY(), chestPos.getZ()));
            world.getServer().runCommand(String.format(
                    "summon minecraft:zombie %d %d %d {NoAI:1b,PersistenceRequired:1b,CustomName:'\"Test Zombie\"'," +
                            "ArmorItems:[{},{},{},{id:\"minecraft:diamond_helmet\",count:1,components:{\"minecraft:enchantments\":{levels:{\"minecraft:protection\":4}}}}]," +
                            "HandItems:[{id:\"minecraft:iron_sword\",count:1},{}]}",
                    zombiePos.getX(), zombiePos.getY(), zombiePos.getZ()));
            world.getServer().runCommand(String.format(
                    "summon minecraft:cow %d %d %d {NoAI:1b}",
                    cowPos.getX(), cowPos.getY(), cowPos.getZ()));
            world.getServer().runCommand("time set midnight");
        });

        context.runOnClient(mc -> {
            zombie.enabled = true;
            zombie.glow = false;
            zombie.drawTitles = true;
            zombie.showHp = true;
            zombie.showDefaultNames = true;
            zombie.showEquippedItems = true;
            config.entities.add(zombie);

            cow.enabled = true;
            cow.drawTracers = false;
            cow.outlineMethod = 1;
            cow.glowColor = Color.GREEN;
            cow.drawOverlay = true;
            cow.overlayColor = new Color(0x60FF00FF, true);
            config.entities.add(cow);

            chest.enabled = true;
            chest.drawTracers = true;
            chest.drawOutline = true;
            chest.tracerColor = Color.YELLOW;
            chest.outlineColor = Color.YELLOW;
            config.blocks.add(chest);

            config.lightLevelConfig.enabled = true;
            config.lightLevelConfig.showLocations = true;
            config.lightLevelConfig.showLightLevelValue = true;
            LightLevel.instance.onChanged();

            marker.x = playerPos.getX() + 0.5;
            marker.y = playerPos.getY() + 3;
            marker.z = playerPos.getZ() + 12.5;
            marker.dimension = mc.level.dimension().location().toString();
            marker.color = Color.CYAN;
            marker.name = "Test Marker";
            marker.enabled = true;
            config.worldMarkersConfig.entries.add(marker);
            config.worldMarkersConfig.enabled = true;

            config.statusOverlayConfig.enabled = true;
            StatusOverlay.instance.setScript(() -> {
                StatusOverlay.instance.addText(StylizedText.of("Status overlay line 1", 0xFFFFFF));
                StatusOverlay.instance.addText(StylizedText.of("Status overlay line 2", 0xFF8080));
            });

            config.explorationMiniMapConfig.enabled = true;
            ChunkOverlayController.instance.ofType(ExplorationMiniMapChunkOverlay.class).onEnabledChanged();

            config.containerSummaryConfig.enabled = true;
            config.shulkerTooltipConfig.enabled = true;
        });

        context.getInput().lookAt(0, 15);
        context.waitTicks(60);
        world.getClientWorld().waitForChunksRender();

        diagnostics.step("world rendering", () -> {
            diagnostics.screenshot("world");
            checkCoherence(context, diagnostics, "world");
        });

        diagnostics.step("scrambled state inside guarded events", () -> {
            scramble = true;
            context.waitTicks(5);
            diagnostics.screenshot("world-scrambled");
            checkCoherence(context, diagnostics, "world-scrambled");
            scramble = false;
        });

        diagnostics.step("exploration minimap", () -> {
            context.getInput().holdKey(options -> options.keyPlayerList);
            context.waitTicks(10);
            diagnostics.screenshot("minimap");
            checkCoherence(context, diagnostics, "minimap");
            context.getInput().releaseKey(options -> options.keyPlayerList);
        });

        diagnostics.step("container summary", () -> {
            context.runOnClient(mc -> mc.gameMode.useItemOn(
                    mc.player,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(chestPos), Direction.UP, chestPos, false)));
            context.waitForScreen(ContainerScreen.class);
            context.waitTicks(5);
            diagnostics.screenshot("chest");
            checkCoherence(context, diagnostics, "chest");
        });

        diagnostics.step("shulker tooltip", () -> {
            double[] cursor = context.computeOnClient(mc -> {
                ContainerScreen screen = (ContainerScreen) mc.screen;
                AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) screen;
                int left = (screen.width - accessor.getWidth_CU()) / 2;
                int top = (screen.height - accessor.getHeight_CU()) / 2;
                Slot slot = screen.getMenu().slots.get(0);
                double scale = mc.getWindow().getGuiScale();
                return new double[] { (left + slot.x + 8) * scale, (top + slot.y + 8) * scale };
            });
            context.getInput().setCursorPos(cursor[0], cursor[1]);
            context.waitTicks(5);
            diagnostics.screenshot("shulker-tooltip");
            checkCoherence(context, diagnostics, "shulker-tooltip");
            context.setScreen(() -> null);
            context.waitTicks(5);
        });

        diagnostics.step("texture export restores pixel pack state", () -> {
            int[] state = context.computeOnClient(mc -> {
                GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
                int id = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId();
                int length;
                try {
                    length = TextureUtils.toPng(id).length;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return new int[] { length, GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT), GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) };
            });
            diagnostics.record("textureExport", List.of(state[0], state[1], state[2]));
            if (state[0] == 0 || state[1] != 4 || state[2] != 0) {
                throw new AssertionError("png length " + state[0] + ", pack alignment " + state[1] + ", pack buffer " + state[2]);
            }
            checkCoherence(context, diagnostics, "texture-export");
        });
    }

    private static void checkCoherence(ClientGameTestContext context, GameTestDiagnostics diagnostics, String name) {
        List<String> mismatches = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            mismatches.addAll(context.computeOnClient(GlStateGuardGameTest::compare));
            context.waitTick();
        }
        diagnostics.record("coherence-" + name, mismatches);
        if (!mismatches.isEmpty()) {
            throw new AssertionError("GlStateManager caches differ from GL state: " + mismatches);
        }
    }

    private static List<String> compare(Minecraft mc) {
        List<String> result = new ArrayList<>();
        try {
            check(result, "blend", bool(field(GlStateManager.class, "BLEND"), "mode"), GL11.glIsEnabled(GL11.GL_BLEND));
            check(result, "depthTest", bool(field(GlStateManager.class, "DEPTH"), "mode"), GL11.glIsEnabled(GL11.GL_DEPTH_TEST));
            check(result, "depthMask", field(field(GlStateManager.class, "DEPTH"), "mask"), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK));
            check(result, "cull", bool(field(GlStateManager.class, "CULL"), "enable"), GL11.glIsEnabled(GL11.GL_CULL_FACE));
            Object blend = field(GlStateManager.class, "BLEND");
            check(result, "blendSrcRgb", field(blend, "srcRgb"), GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB));
            check(result, "blendDstRgb", field(blend, "dstRgb"), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB));
            check(result, "blendSrcAlpha", field(blend, "srcAlpha"), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA));
            check(result, "blendDstAlpha", field(blend, "dstAlpha"), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA));
            int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            check(result, "activeTexture", GlStateManager._getActiveTexture(), active);
            Object[] textures = (Object[]) field(GlStateManager.class, "TEXTURES");
            for (int unit : new int[] { 0, 1, 2, 7 }) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
                check(result, "texture" + unit, field(textures[unit], "binding"), GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D));
                // vanilla doesn't use sampler objects, CheatUtils programs bind one to unit 7
                check(result, "sampler" + unit, 0, GL11.glGetInteger(GL33.GL_SAMPLER_BINDING));
            }
            GL13.glActiveTexture(active);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        return result;
    }

    private static void check(List<String> result, String name, Object cached, Object actual) {
        if (!cached.equals(actual)) {
            result.add(name + ": cached=" + cached + " gl=" + actual);
        }
    }

    private static Object bool(Object owner, String name) throws ReflectiveOperationException {
        return field(field(owner, name), "enabled");
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Class<?> type = owner instanceof Class<?> c ? c : owner.getClass();
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner instanceof Class<?> ? null : owner);
    }

    private record Settings(
            boolean lightLevel,
            boolean lightLevelLocations,
            boolean lightLevelValue,
            boolean worldMarkers,
            boolean statusOverlay,
            boolean miniMap,
            boolean containerSummary,
            boolean shulkerTooltip
    ) {
        Settings(Config config) {
            this(
                    config.lightLevelConfig.enabled,
                    config.lightLevelConfig.showLocations,
                    config.lightLevelConfig.showLightLevelValue,
                    config.worldMarkersConfig.enabled,
                    config.statusOverlayConfig.enabled,
                    config.explorationMiniMapConfig.enabled,
                    config.containerSummaryConfig.enabled,
                    config.shulkerTooltipConfig.enabled);
        }

        void restore(Config config, EntityEspConfig zombie, EntityEspConfig cow, BlockEspConfig chest, WorldMarkersConfig.Entry marker) {
            config.entities.remove(zombie);
            config.entities.remove(cow);
            if (config.blocks.getBlockConfigs().contains(chest)) {
                config.blocks.remove(chest);
            }
            config.lightLevelConfig.enabled = lightLevel;
            config.lightLevelConfig.showLocations = lightLevelLocations;
            config.lightLevelConfig.showLightLevelValue = lightLevelValue;
            LightLevel.instance.onChanged();
            config.worldMarkersConfig.entries.remove(marker);
            config.worldMarkersConfig.enabled = worldMarkers;
            config.statusOverlayConfig.enabled = statusOverlay;
            StatusOverlay.instance.setScript(null);
            if (config.explorationMiniMapConfig.enabled != miniMap) {
                config.explorationMiniMapConfig.enabled = miniMap;
                ChunkOverlayController.instance.ofType(ExplorationMiniMapChunkOverlay.class).onEnabledChanged();
            }
            config.containerSummaryConfig.enabled = containerSummary;
            config.shulkerTooltipConfig.enabled = shulkerTooltip;
        }
    }
}