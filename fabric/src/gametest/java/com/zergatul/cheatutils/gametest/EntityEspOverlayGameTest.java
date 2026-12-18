package com.zergatul.cheatutils.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestServerConnection;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.PlayerModelPart;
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
import java.util.UUID;

/**
 * Entity ESP overlays cover the whole entity, including parts under a partly transparent outer layer.
 * The client-side player has a skin with hat and jacket layers and wears an elytra, the zombie wears an iron helmet.
 * Transparent texels of an outer layer must not clear the overlay mask under it, regardless of the GL blend state.
 * The elytra render type doesn't cull faces, and its wings show back faces from the front.
 * The test checks pixels on the faces, bodies and wings. In the screenshot, both entities are solid magenta.
 */
public class EntityEspOverlayGameTest implements FabricClientGameTest {

    private static final Color OVERLAY_COLOR = new Color(255, 0, 255, 255);

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<EntityEspConfig> settings = EntityEsp.INSTANCE.getSettings();
        EntityEspConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Render overlays", () -> {
                world.getServer().runOnServer(server -> {
                    ServerLevel level = connection.getServerLevel();
                    BlockPos origin = connection.getServerPlayer().blockPosition();

                    Mob zombie = EntityType.ZOMBIE.create(level);
                    zombie.setNoAi(true);
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    place(zombie, origin.offset(1, 0, 3));
                    level.addFreshEntity(zombie);
                });
                context.runOnClient(mc -> {
                    FakePlayer player = new FakePlayer(mc.level);
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
                    place(player, mc.player.blockPosition().offset(-1, 0, 3));
                    mc.level.addEntity(player);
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
                    mc.player.yRotO = mc.player.getYRot();
                    mc.player.xRotO = mc.player.getXRot();
                });
                // wings of players move to the idle pose gradually
                context.waitFor(mc -> mc.level.players().stream().anyMatch(p -> p instanceof FakePlayer fake && Math.PI / 12 - fake.elytraRotX < 0.005));
                context.waitTicks(5);

                List<Probe> probes = context.computeOnClient(mc -> {
                    RenderWorldLastEvent event = RenderWorldLastEvent.last;
                    Vec3 camera = event.getCamera().getPosition();
                    int width = mc.getWindow().getWidth();
                    int height = mc.getWindow().getHeight();
                    List<Probe> result = new ArrayList<>();
                    for (LivingEntity entity : mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(8), e -> e != mc.player)) {
                        String name = entity.getType().toShortString();
                        result.add(project(name + " face", event.getMvp(), camera, entity.getEyePosition(), width, height));
                        result.add(project(name + " body", event.getMvp(), camera, entity.position().add(0, 1.1, 0), width, height));
                        if (entity instanceof FakePlayer) {
                            // the left wing is behind the legs from this angle
                            result.add(project(name + " right wing", event.getMvp(), camera, getRightWingPoint(entity), width, height));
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
                                int color = image.getPixelRGBA(probe.x() + dx, probe.y() + dy); // ABGR
                                if (FastColor.ABGR32.red(color) < 230 || FastColor.ABGR32.green(color) > 25 || FastColor.ABGR32.blue(color) < 230) {
                                    failures.add("%s at (%d, %d) is %06X (BGR)".formatted(probe.name(), probe.x() + dx, probe.y() + dy, color & 0xFFFFFF));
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
        } finally {
            settings.set(previous);
        }
    }

    private static void place(LivingEntity entity, BlockPos pos) {
        entity.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        // face the player
        entity.setYRot(180);
        entity.setYHeadRot(180);
        entity.setYBodyRot(180);
        entity.setOldPosAndRot();
        entity.yHeadRotO = 180;
        entity.yBodyRotO = 180;
    }

    /** A point on the lower part of the wing, below the arm and beside the leg, see ElytraModel, ElytraLayer and LivingEntityRenderer. */
    private static Vec3 getRightWingPoint(LivingEntity entity) {
        Matrix4f model = new Matrix4f()
                .rotateY((float) Math.toRadians(180 - entity.yBodyRot))
                .scale(-1, -1, 1)
                .scale(0.9375f) // PlayerRenderer
                .translate(0, -1.501f, 0)
                .translate(0, 0, 0.125f) // ElytraLayer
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

    /** 1.21.1 doesn't have mannequins. */
    private static class FakePlayer extends RemotePlayer {

        public FakePlayer(ClientLevel level) {
            super(level, new GameProfile(new UUID(0, 0), "FakePlayer"));
            this.setId(-1000);
            byte parts = 0;
            for (PlayerModelPart part : PlayerModelPart.values()) {
                parts |= (byte) part.getMask();
            }
            this.getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, parts);
        }
    }

    private record Probe(String name, int x, int y, int width, int height) {}
}
