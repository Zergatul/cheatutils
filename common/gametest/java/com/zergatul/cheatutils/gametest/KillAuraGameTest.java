package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.KillAuraConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.gametest.utility.PacketRecording;
import com.zergatul.cheatutils.modules.hacks.KillAura;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Kill Aura attacks a husk with each aim mode, and the server applies the damage.
 * The husk stands east of the player, so the rotating modes must turn the player before attacking.
 * <p>
 * In {@code packets.log}, every mode sends {@code ServerboundAttackPacket} followed by {@code ServerboundSwingPacket}.
 * INSTANT sends one rotation packet before the attack.
 * CONTINUOUS_SILENT sends several rotation packets as the player turns step by step.
 * <p>
 * CONTINUOUS_VISIBLE turns the player's view once per tick, and the camera must interpolate the rotation in frames
 * rendered between ticks. Minecraft before 26.3 does not interpolate the local player's view rotation, so CheatUtils
 * adds the interpolation in {@code MixinLocalPlayer}. The {@code cameraFrames} record shows the camera yaw per frame.
 */
public class KillAuraGameTest implements ClientGameTest {

    /** Accessed on the render thread */
    private @Nullable List<CameraFrame> cameraFrames;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<KillAuraConfig> settings = KillAura.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            BlockPos origin = world.getServer().computeOnServer(server -> world.getConnection().getServerPlayer().blockPosition());
            diagnostics.record("origin", origin);
            world.getConnection().waitForChunksRender();

            for (AimMode mode : new AimMode[] { AimMode.NONE, AimMode.INSTANT, AimMode.CONTINUOUS_SILENT }) {
                InteractionConfig attack = InteractionConfig.defaults()
                        .withAimMode(mode)
                        .withRequiresLineOfSight(mode != AimMode.NONE);
                diagnostics.step("Attack with aim mode " + mode, () -> checkAttack(context, world, diagnostics, origin, attack));
            }

            diagnostics.step("Attack with aim mode CONTINUOUS_VISIBLE", () -> checkVisibleRotation(context, world, diagnostics, origin));
        }
    }

    private void checkVisibleRotation(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, BlockPos origin) {
        // slow rotation, so the player turns during several ticks
        InteractionConfig attack = InteractionConfig.defaults()
                .withAimMode(AimMode.CONTINUOUS_VISIBLE)
                .withRequiresLineOfSight(true)
                .withXRotSpeed(90)
                .withYRotSpeed(90);
        context.runOnClient(mc -> {
            Events.AfterRenderWorld.add(this::onRenderWorld);
            cameraFrames = new ArrayList<>();
        });
        context.setFramesPerTick(4);
        checkAttack(context, world, diagnostics, origin, attack);
        context.setFramesPerTick(1);
        List<CameraFrame> frames = context.computeOnClient(mc -> {
            List<CameraFrame> result = cameraFrames;
            cameraFrames = null;
            return result;
        });
        diagnostics.record("cameraFrames", frames);

        // frames in the middle of a tick, while rotation changes
        List<CameraFrame> turning = frames.stream()
                .filter(frame -> frame.partialTick() > 0.1f && frame.partialTick() < 0.9f)
                .filter(frame -> Math.abs(frame.yRot() - frame.yRotO()) > 1)
                .toList();
        if (turning.isEmpty()) {
            throw new AssertionError("No frames were rendered between ticks while the player turned");
        }
        for (CameraFrame frame : turning) {
            if (Math.abs(frame.cameraYRot() - frame.yRot()) < 0.1f) {
                throw new AssertionError("Camera did not interpolate the rotation: " + frame);
            }
        }
    }

    private void onRenderWorld(RenderWorldLastEvent event) {
        if (cameraFrames != null) {
            Minecraft mc = Minecraft.getInstance();
            cameraFrames.add(new CameraFrame(event.getPartialTickTime(), mc.player.yRotO, mc.player.getYRot(), event.getCameraRenderState().yRot));
        }
    }

    private void checkAttack(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, BlockPos origin, InteractionConfig attack) {
        TestServerConnection connection = world.getConnection();
        int huskId = world.getServer().computeOnServer(server -> {
            ServerLevel level = connection.getServerLevel();
            Husk husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            husk.setNoAi(true);
            husk.setPersistenceRequired();
            husk.setPos(origin.getX() + 2.5, origin.getY(), origin.getZ() + 0.5);
            level.addFreshEntity(husk);
            return husk.getId();
        });
        context.waitFor(mc -> mc.level.getEntity(huskId) != null);

        SettingHandle<KillAuraConfig> settings = KillAura.INSTANCE.getSettings();
        try (PacketRecording recording = diagnostics.startPacketRecording()) {
            settings.set(KillAuraConfig.defaults().withEnabled(true).withAttack(attack));
            world.getServer().waitFor(server -> {
                Entity entity = connection.getServerLevel().getEntity(huskId);
                // NeoForge 26.2.0.0-beta skips resolveMobResponsibleForDamage, leaving getLastHurtByMob() empty.
                DamageSource source = entity instanceof Husk husk ? husk.getLastDamageSource() : null;
                return source != null && source.getEntity() == connection.getServerPlayer();
            }, 100);
            settings.set(settings.get().withEnabled(false));
            connection.waitForServerboundPackets();
        }

        float health = world.getServer().computeOnServer(server -> {
            Entity entity = connection.getServerLevel().getEntity(huskId);
            float value = entity instanceof Husk husk ? husk.getHealth() : 0;
            if (entity != null) {
                entity.discard();
            }
            return value;
        });
        diagnostics.record("huskHealth", health);
        if (health >= 20) {
            throw new AssertionError("Server did not damage the husk with aim mode " + attack.aimMode());
        }
    }

    private record CameraFrame(float partialTick, float yRotO, float yRot, float cameraYRot) {}
}