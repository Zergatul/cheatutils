package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.AntiHunger;
import com.zergatul.cheatutils.modules.hacks.NoFall;
import com.zergatul.cheatutils.modules.hacks.fly.FlyHack;
import com.zergatul.cheatutils.scripting.modules.FlyHackApi;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.Vec3;

public class FlyHackGameTest implements FabricClientGameTest {

    private static Boolean lastGround;
    private static MovementTrace trace;

    static {
        Events.BeforeSendPacketClientThread.add((connection, packet) -> {
            if (packet instanceof ServerboundMovePlayerPacket move) {
                lastGround = move.isOnGround();
            }
            if (trace != null) {
                trace.record(packet);
            }
            return true;
        }, Integer.MAX_VALUE);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        var diagnostics = new GameTestDiagnostics(context, this);
        var settings = FlyHack.INSTANCE.getSettings();
        var previous = settings.get();
        var noFall = NoFall.INSTANCE.getSettings();
        var antiHunger = AntiHunger.INSTANCE.getSettings();
        var previousNoFall = noFall.get();
        var previousAntiHunger = antiHunger.get();
        var vanilla = FlyHackConfig.defaults().withEnabled(true)
                .withBypassesEnabled(true).withAntiFlyInterval(5);
        try (var world = context.worldBuilder().create()) {
            var connection = world.getConnection();
            context.waitFor(mc -> mc.player.onGround());
            double floor = context.computeOnClient(mc -> mc.player.getY());
            diagnostics.step("Anti-Hunger only changes vanilla movement", () -> {
                checkGroundChange(context, false, () -> antiHunger.update(config -> config.withEnabled(true)));
                checkCustomPacket(context, true);
            });
            settings.set(vanilla);
            noFall.update(config -> config.withEnabled(true));
            try (var recording = diagnostics.startPacketRecording()) {
                diagnostics.step("Skip drops on solid ground", () -> {
                    context.waitTicks(12);
                    connection.waitForServerboundPackets();
                    double y = world.getServer().computeOnServer(server -> connection.getServerPlayer().getY());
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
                        double serverY = world.getServer().computeOnServer(server -> connection.getServerPlayer().getY());
                        if (Math.abs(y - serverY - vanilla.antiFlyDistance()) < 0.0001) {
                            return;
                        }
                    }
                    throw new AssertionError("Missing server-side drop");
                });
                diagnostics.step("Toggle No Fall while hovering", () -> {
                    settings.set(vanilla.withBypassesEnabled(false));
                    checkGroundChange(context, false, () -> noFall.update(config -> config.withEnabled(false)));
                    checkGroundChange(context, true, () -> noFall.update(config -> config.withEnabled(true)));
                    checkCustomPacket(context, false);
                    settings.set(vanilla);
                });
                diagnostics.step("Natural descent replaces periodic drops", () -> {
                    // During continuous descent packets.log should show only one position per tick.
                    double start = context.computeOnClient(mc -> mc.player.getY());
                    context.getInput().holdKeyFor(o -> o.keyShift, 14);
                    connection.waitForServerboundPackets();
                    double serverY = world.getServer().computeOnServer(server -> connection.getServerPlayer().getY());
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
                    world.getServer().computeOnServer(server -> {
                        var player = connection.getServerPlayer();
                        if (Math.abs(player.getY() - y) > 0.001 || player.getDeltaMovement().y < -0.7) {
                            throw new AssertionError("Unexpected hover: " + player.position() + " " + player.getDeltaMovement());
                        }
                        return true;
                    });
                });
                diagnostics.step("Vanilla Anti-Fly across ticks", () ->
                        checkNormalTicks(context, world, vanilla.withSendExtraTickEndPackets(false)));
                diagnostics.step("Server Jump across ticks", () ->
                        checkNormalTicks(context, world, vanilla.withSendExtraTickEndPackets(false)
                                .withBypassMode(FlyHackConfig.BypassMode.SERVER_JUMP)));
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
            noFall.set(previousNoFall);
            antiHunger.set(previousAntiHunger);
        }
    }

    private static void checkNormalTicks(ClientGameTestContext context, TestSingleplayerContext world, FlyHackConfig config) {
        boolean jump = config.bypassMode() == FlyHackConfig.BypassMode.SERVER_JUMP;
        var movement = new MovementTrace();
        context.runOnClient(mc -> {
            FlyHack.INSTANCE.getSettings().set(config);
            trace = movement;
        });
        try {
            // Speed-only changes must not restart the interval or interrupt a pending drop.
            for (int i = 0; i < 17; i++) {
                FlyHack.INSTANCE.getSettings().set(config.withSpeedBlocksPerSecond(10 + i % 2));
                context.waitTicks(2);
            }
            world.getConnection().waitForServerboundPackets();
            if (jump) {
                double velocity = world.getServer().computeOnServer(server -> world.getConnection().getServerPlayer().getDeltaMovement().y);
                if (velocity < -0.7) {
                    throw new AssertionError("Jump did not reset server velocity: " + velocity);
                }
            }
            context.runOnClient(mc -> {
                if (movement.restores < 3 || (jump && movement.jumps < 3) || (!jump && movement.jumps != 0)) {
                    throw new AssertionError("Unexpected jumps/restores: " + movement.jumps + "/" + movement.restores);
                }
            });

            var input = context.getInput();
            input.holdKey(o -> o.keyUp);
            try {
                input.holdKey(o -> o.keySprint);
                input.holdKeyFor(o -> o.keyJump, 22);
                input.holdKeyFor(o -> o.keyShift, 22);
            } finally {
                input.releaseKey(o -> o.keySprint);
                input.releaseKey(o -> o.keyUp);
            }
            context.waitTicks(25);
        } finally {
            context.runOnClient(mc -> trace = null);
        }
        if (movement.error != null) {
            throw new AssertionError(movement.error);
        }
    }

    private static class MovementTrace {
        private int tickEnd = -1;
        private int positionTick = -1;
        private int groundTick = -1;
        private int jumps;
        private int restores;
        private boolean offset;
        private String error;

        void record(Packet<?> packet) {
            var player = Minecraft.getInstance().player;
            int tick = player.tickCount;
            if (packet instanceof ServerboundClientTickEndPacket) {
                if (tick == tickEnd) {
                    error = "Duplicate tick end at " + tick;
                }
                tickEnd = tick;
            } else if (packet instanceof ServerboundMovePlayerPacket.StatusOnly status && status.isOnGround()) {
                groundTick = tick;
            } else if (packet instanceof ServerboundMovePlayerPacket move && move.hasPosition()) {
                Vec3 actual = player.position();
                if (tick == positionTick || move.getX(0) != actual.x || move.getZ(0) != actual.z) {
                    error = "Duplicate position or changed X/Z at " + tick;
                }
                positionTick = tick;
                if (groundTick == tick) {
                    if (move.isOnGround()) {
                        error = "No Fall overrode Server Jump at " + tick;
                    }
                    jumps++;
                }
                boolean changed = Math.abs(move.getY(0) - actual.y) > 0.0001;
                if (offset && !changed) {
                    restores++;
                }
                offset = changed;
            }
        }
    }

    private static void checkGroundChange(ClientGameTestContext context, boolean expected, Runnable change) {
        context.runOnClient(mc -> {
            lastGround = null;
            change.run();
        });
        context.waitTicks(2);
        context.runOnClient(mc -> {
            if (lastGround == null || lastGround != expected) {
                throw new AssertionError("Expected onGround=" + expected + ", received " + lastGround);
            }
        });
    }

    private static void checkCustomPacket(ClientGameTestContext context, boolean onGround) {
        context.runOnClient(mc -> {
            lastGround = null;
            mc.player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(onGround, false));
            if (lastGround == null || lastGround != onGround) {
                throw new AssertionError("Custom ground flag was overwritten");
            }
        });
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