package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry.OutlineAlignment;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.awt.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Entity ESP overlays cover the whole entity, including parts under a partly transparent outer layer.
 * The mannequin has a skin with hat and jacket layers and wears an elytra, the zombie wears an iron helmet.
 * Transparent texels of an outer layer must not clear the overlay mask under it, regardless of the GL blend state.
 * The elytra render type doesn't cull faces, and its wings show back faces from the front.
 * The test checks pixels on the faces, bodies and wings. In the screenshot, both entities are solid magenta.
 */
public class EntityEspOverlayGameTest implements ClientGameTest {

    private static final Color OVERLAY_COLOR = new Color(255, 0, 255, 255);

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<EntityEspConfig> settings = EntityEsp.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Render overlays", () -> {
                world.getServer().runOnServer(server -> {
                    ServerLevel level = connection.getServerLevel();
                    BlockPos origin = connection.getServerPlayer().blockPosition();

                    Mannequin mannequin = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
                    mannequin.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
                    place(mannequin, origin.offset(-1, 0, 3));
                    level.addFreshEntity(mannequin);

                    Mob zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
                    zombie.setNoAi(true);
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    place(zombie, origin.offset(1, 0, 3));
                    level.addFreshEntity(zombie);
                });
                context.waitFor(mc -> mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(8), e -> e != mc.player).size() == 2);
                settings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(
                        EntityEspEntry.defaults(LivingEntity.class)
                                .withEnabled(true)
                                .withDrawTracers(false)
                                .withDrawOutline(false)
                                .withDrawOverlay(true)
                                .withOverlayColor(OVERLAY_COLOR))));
                context.runOnClient(mc -> {
                    mc.player.setYRot(0);
                    mc.player.setXRot(10);
                    mc.player.setOldRot();
                });
                context.waitTicks(5);

                List<Probe> probes = context.computeOnClient(mc -> {
                    var state = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
                    Matrix4f mvp = new Matrix4f(state.projectionMatrix).mul(state.viewRotationMatrix);
                    Vec3 camera = state.pos;
                    int width = mc.getWindow().getWidth();
                    int height = mc.getWindow().getHeight();
                    List<Probe> result = new ArrayList<>();
                    for (LivingEntity entity : mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(8), e -> e != mc.player)) {
                        String name = entity.getType().toShortString();
                        result.add(project(name + " face", mvp, camera, entity.getEyePosition(), width, height));
                        result.add(project(name + " body", mvp, camera, entity.position().add(0, 1.1, 0), width, height));
                        if (entity instanceof Mannequin) {
                            // the left wing is behind the legs from this angle
                            result.add(project(name + " right wing", mvp, camera, getRightWingPoint(entity), width, height));
                        }
                    }
                    return result;
                });
                diagnostics.record("probes", probes);

                Path path = context.takeScreenshot("EntityEspOverlayGameTest-overlay");
                diagnostics.record("screenshot", path.getFileName().toString());
                List<String> failures = new ArrayList<>();
                try (InputStream stream = Files.newInputStream(path); NativeImage image = NativeImage.read(stream)) {
                    if (image.getWidth() != probes.getFirst().width() || image.getHeight() != probes.getFirst().height()) {
                        throw new AssertionError("Unexpected screenshot size %dx%d".formatted(image.getWidth(), image.getHeight()));
                    }
                    for (Probe probe : probes) {
                        for (int dx = -3; dx <= 3; dx++) {
                            for (int dy = -3; dy <= 3; dy++) {
                                int color = image.getPixel(probe.x() + dx, probe.y() + dy);
                                if (ARGB.red(color) < 230 || ARGB.green(color) > 25 || ARGB.blue(color) < 230) {
                                    failures.add("%s at (%d, %d) is %06X".formatted(probe.name(), probe.x() + dx, probe.y() + dy, color & 0xFFFFFF));
                                }
                            }
                        }
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                if (!failures.isEmpty()) {
                    throw new AssertionError("Overlay is missing on %d pixels, first: %s".formatted(failures.size(), failures.getFirst()));
                }
            });

            // Entity ESP selects entries during render state extraction. The stripped client has no renderer.
            EntityEspEntry outline = EntityEspEntry.defaults(Mannequin.class).withEnabled(true)
                    .withDrawTracers(false).withOutlineMethod(1).withOutlineColor(Color.CYAN);
            EntityEspEntry overlay = EntityEspEntry.defaults(LivingEntity.class).withEnabled(true)
                    .withDrawTracers(false).withDrawOutline(false).withDrawOverlay(true).withOverlayColor(OVERLAY_COLOR);
            EntityEspEntry both = outline.withType(Entity.class).withDrawOverlay(true)
                    .withOutlineColor(Color.RED).withOverlayColor(Color.RED);
            diagnostics.step("Outline and overlay come from different entries", () -> {
                settings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(outline, overlay, both)));
                checkColors(context, "separate-entries", true, true);
            });
            diagnostics.step("Out-of-range and disabled entries are skipped", () -> {
                EntityEspEntry near = both.withType(Mannequin.class).withMaxDistance(1);
                EntityEspEntry disabled = both.withType(LivingEntity.class).withEnabled(false);
                settings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(near, disabled, outline.withType(Entity.class))));
                checkColors(context, "outline-only", true, false);
                settings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(near, disabled)));
                checkColors(context, "no-match", false, false);
            });
            diagnostics.step("Mod outline width and alignment", () -> {
                EntityEspEntry entry = outline.withDrawOverlay(true).withOverlayColor(OVERLAY_COLOR);
                try (NativeImage mask = renderMannequin(context, entry.withDrawOutline(false), "mask")) {
                    Point edge = findTopEdge(mask);
                    checkOutline(context, mask, edge, entry, 1, 0);
                    checkOutline(context, mask, edge, entry.withOutlineWidth(2.5), 2.5, 0);
                    checkOutline(context, mask, edge, entry.withOutlineAlignment(OutlineAlignment.CENTER), 0.5, 0.5);
                    checkOutline(context, mask, edge, entry.withOutlineAlignment(OutlineAlignment.CENTER).withOutlineWidth(4), 2, 2);
                    checkOutline(context, mask, edge, entry.withOutlineAlignment(OutlineAlignment.OUTSIDE).withOutlineWidth(3), 0, 3);
                }
            });
        }
    }

    private static NativeImage renderMannequin(ClientGameTestContext context, EntityEspEntry entry, String name) {
        EntityEsp.INSTANCE.getSettings().set(EntityEspConfig.defaults().withEntries(ImmutableList.from(entry)));
        context.waitTicks(2);
        Path path = context.takeScreenshot("EntityEspOverlayGameTest-" + name);
        try (InputStream stream = Files.newInputStream(path)) {
            return NativeImage.read(stream);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // Find a flat stretch of the mannequin's magenta head against the sky.
    private static Point findTopEdge(NativeImage mask) {
        for (int y = 4; y < mask.getHeight() / 2; y++) {
            int run = 0;
            for (int x = mask.getWidth() / 2; x < mask.getWidth(); x++) {
                int color = mask.getPixel(x, y);
                run = ARGB.red(color) > 220 && ARGB.green(color) < 10 && ARGB.blue(color) > 220 ? run + 1 : 0;
                if (run == 17) {
                    return new Point(x - 8, y);
                }
            }
        }
        throw new AssertionError("Cannot find top edge of mannequin");
    }

    private static void checkOutline(ClientGameTestContext context, NativeImage mask, Point edge, EntityEspEntry entry, double inner, double outer) {
        String name = entry.outlineAlignment() + "-" + entry.outlineWidth();
        try (NativeImage image = renderMannequin(context, entry, name)) {
            // Cyan has no red, so the drop in red measures coverage on both the sky and the overlay.
            for (int dy = -4; dy < 4; dy++) {
                double coverage = Math.clamp(dy >= 0 ? inner - dy : outer + dy + 1, 0, 1);
                int original = ARGB.red(mask.getPixel(edge.x, edge.y + dy));
                int actual = ARGB.red(image.getPixel(edge.x, edge.y + dy));
                double expected = original * (1 - coverage);
                if (Math.abs(actual - expected) > 5) {
                    throw new AssertionError("%s at dy=%d: expected red %.1f, got %d".formatted(name, dy, expected, actual));
                }
            }
        }
    }

    private static void checkColors(ClientGameTestContext context, String name, boolean outline, boolean overlay) {
        context.waitTicks(5);
        Path path = context.takeScreenshot("EntityEspOverlayGameTest-" + name);
        int cyan = 0;
        int magenta = 0;
        int red = 0;
        int diagonal = 0;
        try (InputStream stream = Files.newInputStream(path); NativeImage image = NativeImage.read(stream)) {
            // The mannequin is on the right. Exclude the crosshair and HUD.
            for (int x = image.getWidth() / 2 + 10; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight() * 3 / 4; y++) {
                    int rgb = image.getPixel(x, y) & 0xFFFFFF;
                    // A diagonal-only contact blends ~41% cyan into the magenta overlay.
                    if (ARGB.blue(rgb) > 230 && Math.abs(ARGB.green(rgb) - 105) < 10 && Math.abs(ARGB.red(rgb) - 149) < 10) {
                        diagonal++;
                    }
                    switch (rgb) {
                        case 0x00FFFF -> cyan++;
                        case 0xFF00FF -> magenta++;
                        case 0xFF0000 -> red++;
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        if ((cyan > 50) != outline || (magenta > 50) != overlay || red > 50) {
            throw new AssertionError("%s: %d cyan outline, %d magenta overlay and %d unexpected red pixels".formatted(name, cyan, magenta, red));
        }
        if (outline && overlay && diagonal == 0) {
            throw new AssertionError("Missing partial coverage on diagonal edges");
        }
    }

    private static void place(LivingEntity entity, BlockPos pos) {
        entity.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        // face the player
        entity.setYRot(180);
        entity.setYHeadRot(180);
        entity.setYBodyRot(180);
    }

    /** A point on the lower part of the wing, below the arm and beside the leg, see ElytraModel, WingsLayer and LivingEntityRenderer. */
    private static Vec3 getRightWingPoint(LivingEntity entity) {
        Matrix4f model = new Matrix4f()
                .rotateY((float) Math.toRadians(180 - entity.yBodyRot))
                .scale(-1, -1, 1)
                .scale(0.9375f) // AvatarRenderer
                .translate(0, -1.501f, 0)
                .translate(0, 0, 0.125f) // WingsLayer
                .scale(1 / 16f)
                .translate(-5, 0, 0)
                .rotateZYX((float) Math.PI / 12, 0, (float) Math.PI / 12);
        Vector4f point = model.transform(new Vector4f(3, 17, 1, 1));
        return entity.position().add(point.x, point.y, point.z);
    }

    private static Probe project(String name, Matrix4f mvp, Vec3 camera, Vec3 point, int width, int height) {
        Vector4f clip = mvp.transform(new Vector4f(
                (float) (point.x - camera.x),
                (float) (point.y - camera.y),
                (float) (point.z - camera.z),
                1));
        int x = Math.round((clip.x / clip.w + 1) / 2 * width);
        int y = Math.round((1 - clip.y / clip.w) / 2 * height);
        return new Probe(name, x, y, width, height);
    }

    private record Probe(String name, int x, int y, int width, int height) {}
}