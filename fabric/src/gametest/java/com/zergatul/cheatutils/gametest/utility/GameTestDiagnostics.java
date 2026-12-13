package com.zergatul.cheatutils.gametest.utility;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Map;

/** Call from the game test thread. Each entry is written immediately so it survives a later crash. */
public class GameTestDiagnostics {

    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();

    private final ClientGameTestContext context;
    private final String test;
    private final Path directory = FabricLoader.getInstance().getGameDir();
    private PacketRecording recording;

    public GameTestDiagnostics(ClientGameTestContext context, FabricClientGameTest test) {
        this.context = context;
        this.test = test.getClass().getSimpleName();
    }

    public void log(String message) {
        LogManager.getLogger(GameTestDiagnostics.class).info("[{}] {}", test, message);
        write("log", null, message);
    }

    /** Pass small JSON-serializable values, such as a BlockPos, a record or a number. */
    public void record(String name, Object value) {
        write("record", name, value);
    }

    public void snapshot(String name) {
        write("snapshot", name, context.computeOnClient(GameTestDiagnostics::capture));
    }

    public void screenshot(String name) {
        String filename = test + "-" + name.replaceAll("[^a-zA-Z0-9._-]+", "-");
        Path path = context.takeScreenshot(filename);
        write("screenshot", name, directory.relativize(path).toString().replace('\\', '/'));
    }

    /** Use try-with-resources to stop recording even if a wait or assertion fails. */
    public PacketRecording startPacketRecording() {
        recording = context.computeOnClient(mc -> new PacketRecording(context, directory.resolve("packets.log"), test));
        return recording;
    }

    public void stopPacketRecording() {
        if (recording != null) {
            recording.close();
            recording = null;
        }
    }

    /** Wrap actions inside the world scope so failure diagnostics run before disconnect. */
    public void step(String name, Runnable action) {
        write("step", name, "started");
        try {
            action.run();
        } catch (RuntimeException | Error failure) {
            attempt(failure, () -> write("failure", name, failure.toString()));
            attempt(failure, () -> snapshot(name));
            attempt(failure, () -> screenshot(name));
            throw failure;
        }
        write("step", name, "passed");
    }

    private static void attempt(Throwable failure, Runnable capture) {
        try {
            capture.run();
        } catch (RuntimeException | Error secondary) {
            failure.addSuppressed(secondary);
        }
    }

    private void write(String type, String name, Object value) {
        Entry entry = new Entry(Instant.now().toString(), test, type, name, value);
        try {
            Files.writeString(directory.resolve("diagnostics.jsonl"), GSON.toJson(entry) + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Snapshot capture(Minecraft mc) {
        Camera camera = mc.gameRenderer.mainCamera();
        return new Snapshot(
                mc.level == null ? null : mc.level.dimension().identifier().toString(),
                mc.player == null ? null : new PlayerState(
                        mc.player.tickCount, mc.player.position(), mc.player.getXRot(), mc.player.getYRot(),
                        mc.player.onGround(), mc.player.getInventory().getSelectedSlot(),
                        BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString()),
                mc.level == null || !camera.isInitialized() ? null : new CameraState(
                        camera.position(), camera.xRot(), camera.yRot(), camera.isDetached()),
                mc.gui.screen() == null ? null : mc.gui.screen().getClass().getName(),
                crosshair(mc.hitResult));
    }

    private static Map<String, Object> crosshair(HitResult hit) {
        if (hit == null) {
            return null;
        }
        if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult block) {
            return Map.of("type", hit.getType(), "position", block.getBlockPos(), "face", block.getDirection());
        }
        if (hit instanceof EntityHitResult entity) {
            return Map.of("type", hit.getType(), "id", entity.getEntity().getId(),
                    "entityType", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getEntity().getType()).toString());
        }
        return Map.of("type", hit.getType());
    }

    private record Entry(String time, String test, String type, String name, Object value) {}
    private record Snapshot(String dimension, PlayerState player, CameraState camera, String screen, Map<String, Object> crosshair) {}
    private record PlayerState(int tick, Vec3 position, float pitch, float yaw, boolean onGround, int selectedSlot, String mainHand) {}
    private record CameraState(Vec3 position, float pitch, float yaw, boolean detached) {}
}