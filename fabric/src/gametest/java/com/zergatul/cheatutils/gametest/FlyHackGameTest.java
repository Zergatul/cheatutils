package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.FlyHack;
import com.zergatul.cheatutils.scripting.modules.FlyHackApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

public class FlyHackGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        var diagnostics = new GameTestDiagnostics(context, this);
        var settings = FlyHack.INSTANCE.getSettings();
        var previous = settings.get();
        var vanilla = FlyHackConfig.defaults().withEnabled(true).withOnGroundFlag(true)
                .withBypassesEnabled(true).withAntiFlyInterval(5);
        try (var world = context.worldBuilder().create()) {
            var connection = world.getConnection();
            context.waitFor(mc -> mc.player.onGround());
            double floor = context.computeOnClient(mc -> mc.player.getY());
            settings.set(vanilla);
            try (var recording = diagnostics.startPacketRecording()) {
                diagnostics.step("Skip drops on solid ground", () -> {
                    context.waitTicks(12);
                    connection.waitForServerboundPackets();
                    double y = world.getServer().computeOnServer(_ -> connection.getServerPlayer().getY());
                    if (y != floor) {
                        throw new AssertionError("Unexpected ground offset: " + (y - floor));
                    }
                });
                diagnostics.step("Drop only on the server while hovering", () -> {
                    context.getInput().holdKeyFor(o -> o.keyJump, 40);
                    context.waitTicks(45);
                    double y = context.computeOnClient(mc -> mc.player.getY());
                    if (y < floor + 8) {
                        throw new AssertionError("Failed to take off");
                    }
                    for (int i = 0; i < 15; i++) {
                        context.waitTicks(1);
                        connection.waitForServerboundPackets();
                        double serverY = world.getServer().computeOnServer(_ -> connection.getServerPlayer().getY());
                        if (Math.abs(y - serverY - vanilla.antiFlyDistance()) < 0.0001) {
                            return;
                        }
                    }
                    throw new AssertionError("Missing server-side drop");
                });
                diagnostics.step("Natural descent replaces periodic drops", () -> {
                    // During continuous descent packets.log should show only one position per tick.
                    double start = context.computeOnClient(mc -> mc.player.getY());
                    context.getInput().holdKeyFor(o -> o.keyShift, 14);
                    connection.waitForServerboundPackets();
                    double serverY = world.getServer().computeOnServer(_ -> connection.getServerPlayer().getY());
                    if (start - serverY < 2) {
                        throw new AssertionError("Unexpected descent: " + start + " -> " + serverY);
                    }
                    context.waitTicks(25);
                });
                diagnostics.step("Server jump limits accumulated velocity", () -> {
                    settings.set(vanilla.withBypassMode(FlyHackConfig.BypassMode.SERVER_JUMP));
                    double y = context.computeOnClient(mc -> mc.player.getY());
                    context.waitTicks(110);
                    connection.waitForServerboundPackets();
                    world.getServer().computeOnServer(_ -> {
                        var player = connection.getServerPlayer();
                        if (Math.abs(player.getY() - y) > 0.001 || player.getDeltaMovement().y < -0.7) {
                            throw new AssertionError("Unexpected hover: " + player.position() + " " + player.getDeltaMovement());
                        }
                        return true;
                    });
                });
            }

            diagnostics.step("Measure steady flight speed", () -> {
                var api = new FlyHackApi();
                api.setFlySpeed(12);
                if (api.getFlySpeed() != 12 || settings.get().speedBlocksPerSecond() != 12) {
                    throw new AssertionError("Script and config speed must both be in blocks per second");
                }
                var input = context.getInput();
                input.holdKey(o -> o.keyUp);
                try {
                    context.waitTicks(65);
                    checkSpeed(context, 12, 0);
                    input.holdKey(o -> o.keySprint);
                    input.holdKey(o -> o.keyJump);
                    context.waitTicks(65);
                    checkSpeed(context, 24, 8.27);
                } finally {
                    input.releaseKey(o -> o.keyJump);
                    input.releaseKey(o -> o.keySprint);
                    input.releaseKey(o -> o.keyUp);
                }
            });
        } finally {
            settings.set(previous);
        }
    }

    private static void checkSpeed(ClientGameTestContext context, double horizontal, double vertical) {
        var start = context.computeOnClient(mc -> mc.player.position());
        context.waitTicks(20);
        var delta = context.computeOnClient(mc -> mc.player.position().subtract(start));
        if (Math.abs(delta.horizontalDistance() - horizontal) > 0.1 || Math.abs(delta.y - vertical) > 0.1) {
            throw new AssertionError("Unexpected movement over 20 ticks: " + delta);
        }
    }
}