package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.TeleportHack;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * TeleportHack predicts the server's movement checks so it only sends positions the server accepts.
 * On 1.20.1 the prediction follows the 1.20.1 server ({@code ServerGamePacketListenerImpl.handleMovePlayer},
 * {@code isPlayerCollidingWithAnythingNew}, {@code Entity.collide}), which differs from 1.21.11.
 * Each step asserts the client result, the server position and that the server didn't send a position correction.
 * The low wall step also sends the rejected position directly, to prove that the server would correct it.
 * The integrated server owner skips the "moved too quickly" check, so the packet budget isn't covered here.
 */
public class TeleportHackGameTest implements ClientGameTest {

    // Position corrections received since the last teleport, client thread only. The packet event has no unsubscribe operation.
    private static List<String> corrections;

    static {
        Events.BeforeHandlePacketClientThread.add((listener, packet) -> {
            if (corrections != null && packet instanceof ClientboundPlayerPositionPacket) {
                corrections.add(packet.toString());
            }
            return true;
        });
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().allowCommands().create()) {
            world.getConnection().waitForChunksRender();
            run(context, diagnostics, world);
        }
    }

    private void run(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world) {
        context.getInput().lookAt(0, 0);
        context.waitFor(mc -> mc.player.onGround());
        context.waitTicks(5);

        diagnostics.step("vertical teleport up", () -> {
            Result result = teleport(context, world, () -> TeleportHack.INSTANCE.verticalTeleport(5));
            diagnostics.record("vertical", result.toMap());
            check(result.success && result.delta().y > 4 && result.corrections.isEmpty(), "vertical " + result.toMap());
        });

        context.waitFor(mc -> mc.player.onGround());
        context.waitTicks(5);

        diagnostics.step("vertical teleport passes a ceiling", () -> {
            BlockPos feet = feet(world);
            world.getServer().runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone",
                    feet.getX() - 1, feet.getY() + 3, feet.getZ() - 1, feet.getX() + 1, feet.getY() + 3, feet.getZ() + 1));
            context.waitFor(mc -> !mc.level.getBlockState(feet.above(3)).isAir());

            // The server ignores the vertical part of a wrong movement ("j > -0.5 || j < 0.5" is always true),
            // so a free position above the ceiling is accepted
            Result result = teleport(context, world, () -> TeleportHack.INSTANCE.verticalTeleport(5));
            diagnostics.record("ceiling", result.toMap());
            check(result.success && result.delta().y > 4, "position " + result.toMap());
            check(result.corrections.isEmpty(), "server should accept " + result.toMap());

            world.getServer().runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air",
                    feet.getX() - 1, feet.getY() + 3, feet.getZ() - 1, feet.getX() + 1, feet.getY() + 3, feet.getZ() + 1));
            world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d.5 %d %d.5", feet.getX(), feet.getY(), feet.getZ()));
        });

        context.waitFor(mc -> mc.player.onGround());
        context.waitTicks(5);

        diagnostics.step("crosshair teleport passes a low wall", () -> {
            // step height is 1 block on the server, so it accepts the path over the wall
            BlockPos feet = feet(world);
            int wallZ = buildWall(context, world, feet, "stone");
            lookOverWall(context, feet);

            Result result = teleport(context, world, () -> TeleportHack.INSTANCE.teleportToCrosshair(15));
            Map<String, Object> m = result.toMap();
            m.put("wallZ", wallZ);
            diagnostics.record("lowWall", m);
            check(result.success, "teleport should succeed " + m);
            check(result.after.z > wallZ + 1.3, "position " + m);
            check(result.corrections.isEmpty(), "server should accept " + m);

            removeWall(context, world, feet, wallZ);
        });

        context.waitFor(mc -> mc.player.onGround());
        context.waitTicks(5);

        diagnostics.step("crosshair teleport stops before a fence", () -> {
            BlockPos feet = feet(world);
            int wallZ = buildWall(context, world, feet, "oak_fence");
            double maxZ = wallZ + 0.375 - 0.3 + 1e-6;
            lookOverWall(context, feet);

            // the ground target is free, but the horizontal path goes through the fence, so the server would reject it
            Result result = teleport(context, world, () -> TeleportHack.INSTANCE.teleportToCrosshair(15));
            Map<String, Object> m = result.toMap();
            m.put("wallZ", wallZ);
            diagnostics.record("fence", m);
            check(result.success, "teleport should succeed " + m);
            check(result.delta().z > 0.5 && result.after.z <= maxZ, "position " + m);
            check(result.corrections.isEmpty(), "server should accept " + m);

            // control: sending the ground target directly makes the server correct the position
            Result control = teleport(context, world, () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(mc.player.getX(), mc.player.getY(), feet.getZ() + 9.5, true));
                return true;
            });
            diagnostics.record("fenceControl", control.toMap());
            check(!control.corrections.isEmpty(), "server should reject the path through the fence " + control.toMap());

            removeWall(context, world, feet, wallZ);
        });

        context.waitFor(mc -> mc.player.onGround());
        context.waitTicks(5);

        diagnostics.step("crosshair teleport backs off from a wall", () -> {
            BlockPos feet = feet(world);
            int wallZ = feet.getZ() + 4;
            world.getServer().runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone",
                    feet.getX() - 2, feet.getY(), wallZ, feet.getX() + 2, feet.getY() + 3, wallZ));
            context.waitFor(mc -> !mc.level.getBlockState(new BlockPos(feet.getX(), feet.getY() + 1, wallZ)).isAir());
            context.getInput().lookAt(0, 0);
            context.waitTicks(2);

            Result result = teleport(context, world, () -> TeleportHack.INSTANCE.teleportToCrosshair(10));
            Map<String, Object> m = result.toMap();
            m.put("wallZ", wallZ);
            diagnostics.record("crosshair", m);
            check(result.success, "teleport should succeed " + m);
            check(result.delta().z > 2 && result.after.z <= wallZ - 0.3 + 1e-6, "position " + m);
            check(result.corrections.isEmpty(), "server should accept " + m);
        });
    }

    // one block high wall across the path, 2 blocks ahead
    private static int buildWall(ClientGameTestContext context, TestSingleplayerContext world, BlockPos feet, String block) {
        int wallZ = feet.getZ() + 2;
        fillWall(world, feet, wallZ, block);
        context.waitFor(mc -> !mc.level.getBlockState(new BlockPos(feet.getX(), feet.getY(), wallZ)).isAir());
        return wallZ;
    }

    private static void removeWall(ClientGameTestContext context, TestSingleplayerContext world, BlockPos feet, int wallZ) {
        fillWall(world, feet, wallZ, "air");
        world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d.5 %d %d.5", feet.getX(), feet.getY(), feet.getZ()));
        context.waitFor(mc -> mc.level.getBlockState(new BlockPos(feet.getX(), feet.getY(), wallZ)).isAir() && mc.player.blockPosition().equals(feet));
    }

    private static void fillWall(TestSingleplayerContext world, BlockPos feet, int wallZ, String block) {
        world.getServer().runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s",
                feet.getX() - 2, feet.getY(), wallZ, feet.getX() + 2, feet.getY(), wallZ, block));
    }

    // look at the ground 9 blocks ahead
    private static void lookOverWall(ClientGameTestContext context, BlockPos feet) {
        float pitch = context.computeOnClient(mc -> {
            Vec3 eye = mc.player.getEyePosition();
            return (float) Math.toDegrees(Math.atan2(eye.y - feet.getY(), feet.getZ() + 9.5 - eye.z));
        });
        context.getInput().lookAt(0, pitch);
        context.waitTicks(2);
    }

    private static Result teleport(ClientGameTestContext context, TestSingleplayerContext world, Supplier<Boolean> action) {
        context.runOnClient(mc -> corrections = new ArrayList<>());
        try {
            Vec3 before = serverPos(world);
            boolean success = context.computeOnClient(mc -> action.get());
            world.getConnection().waitForServerboundPackets();
            Vec3 after = serverPos(world);
            world.getConnection().waitForClientboundPackets();
            return new Result(success, before, after, context.computeOnClient(mc -> List.copyOf(corrections)));
        } finally {
            context.runOnClient(mc -> corrections = null);
        }
    }

    private static BlockPos feet(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).blockPosition());
    }

    private static Vec3 serverPos(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).position());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private record Result(boolean success, Vec3 before, Vec3 after, List<String> corrections) {

        public Vec3 delta() {
            return after.subtract(before);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("success", success);
            m.put("before", before.toString());
            m.put("after", after.toString());
            m.put("corrections", corrections);
            return m;
        }
    }
}
