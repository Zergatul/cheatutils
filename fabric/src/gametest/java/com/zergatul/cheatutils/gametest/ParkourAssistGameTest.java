package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.ParkourAssist;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Player walks towards a 2 blocks wide gap. Without Parkour Assist the player falls into it. With Parkour Assist the
 * player jumps at the edge and lands on the other side.
 */
public class ParkourAssistGameTest implements FabricClientGameTest {

    private static final int GAP_START = 3;
    private static final int GAP_WIDTH = 2;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        boolean previous = ParkourAssist.INSTANCE.isEnabled();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            Vec3 start = world.getServer().computeOnServer(server -> {
                ServerLevel level = connection.getServerLevel();
                BlockPos feet = connection.getServerPlayer().blockPosition();
                for (int dz = GAP_START; dz < GAP_START + GAP_WIDTH; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dy = 1; dy <= 3; dy++) {
                            level.setBlock(feet.offset(dx, -dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        }
                    }
                }
                return Vec3.atBottomCenterOf(feet);
            });
            connection.waitForChunksRender();

            diagnostics.step("Player falls into the gap without Parkour Assist", () -> {
                ParkourAssist.INSTANCE.disable();
                Vec3 end = walk(context, world, diagnostics, start, "disabled");
                if (end.y > start.y - 1) {
                    throw new AssertionError("Player didn't fall into the gap: " + end);
                }
            });

            diagnostics.step("Player jumps over the gap with Parkour Assist", () -> {
                ParkourAssist.INSTANCE.enable();
                Vec3 end = walk(context, world, diagnostics, start, "enabled");
                if (end.y != start.y || end.z < start.z + GAP_START + GAP_WIDTH) {
                    throw new AssertionError("Player didn't land behind the gap: " + end);
                }
            });
        } finally {
            if (previous) {
                ParkourAssist.INSTANCE.enable();
            } else {
                ParkourAssist.INSTANCE.disable();
            }
        }
    }

    /** @return player position after walking forward until the player is behind the gap or in it */
    private static Vec3 walk(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, Vec3 start, String name) {
        TestServerConnection connection = world.getConnection();
        world.getServer().runOnServer(server -> connection.getServerPlayer().connection.teleport(start.x, start.y, start.z, 0, 0));
        context.waitFor(mc -> mc.player.position().distanceTo(start) < 1e-3 && mc.player.onGround());
        context.getInput().lookAt(0, 0);

        double maxY = start.y;
        context.getInput().holdKey(options -> options.keyUp);
        try {
            for (int i = 0; i < 60; i++) {
                context.waitTicks(1);
                Vec3 position = context.computeOnClient(mc -> mc.player.position());
                maxY = Math.max(maxY, position.y);
                if (position.z > start.z + GAP_START + GAP_WIDTH + 1 || position.y < start.y - 1) {
                    break;
                }
            }
        } finally {
            context.getInput().releaseKey(options -> options.keyUp);
        }
        context.waitFor(mc -> mc.player.onGround());

        Vec3 end = context.computeOnClient(mc -> mc.player.position());
        diagnostics.record(name + "-maxRise", maxY - start.y);
        diagnostics.record(name + "-end", end.subtract(start).toString());
        return end;
    }
}