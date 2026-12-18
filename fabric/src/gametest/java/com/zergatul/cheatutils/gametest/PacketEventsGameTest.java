package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.NoFallConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.Blink;
import com.zergatul.cheatutils.modules.hacks.FakeLag;
import com.zergatul.cheatutils.modules.hacks.NoFall;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Checks the client-thread packet events and the modules that cancel, delay or modify packets with them.
 * On 1.21.1 there is no {@code PacketProcessor}: {@code MixinPacketUtils} wraps the task that
 * {@code PacketUtils.ensureRunningOnSameThread} schedules, and {@code utils.PacketUtils} replays captured packets.
 * Experience packets are used as a marker: the server sends one for each {@code xp set} command.
 */
public class PacketEventsGameTest implements FabricClientGameTest {

    // Client thread only. The packet event has no unsubscribe operation.
    private static List<Integer> levels;
    private static boolean cancel;

    static {
        Events.BeforeHandlePacketClientThread.add((listener, packet) -> {
            if (levels != null && packet instanceof ClientboundSetExperiencePacket experience) {
                ClientThread.assertCurrent();
                levels.add(experience.getExperienceLevel());
                return !cancel;
            }
            return true;
        });
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<NoFallConfig> noFall = NoFall.INSTANCE.getSettings();
        NoFallConfig previous = noFall.get();

        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world.getClientWorld().waitForChunksRender();
            context.getInput().lookAt(0, 0);
            context.waitFor(mc -> mc.player.onGround());
            run(context, diagnostics, world, noFall);
        } finally {
            context.runOnClient(mc -> {
                levels = null;
                cancel = false;
                noFall.set(previous);
            });
        }
    }

    private void run(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, SettingHandle<NoFallConfig> noFall) {
        diagnostics.step("server packet event runs once per packet", () -> {
            record(context, false);
            setLevel(world, 5);
            context.waitFor(mc -> mc.player.experienceLevel == 5);
            context.waitTicks(5);
            checkLevels(context, List.of(5));
        });

        diagnostics.step("cancelled server packet is not handled", () -> {
            record(context, true);
            setLevel(world, 7);
            context.waitFor(mc -> !levels.isEmpty());
            context.waitTicks(5);
            checkLevels(context, List.of(7));
            check(clientLevel(context) == 5, "client level " + clientLevel(context));

            record(context, false);
            setLevel(world, 9);
            context.waitFor(mc -> mc.player.experienceLevel == 9);
        });

        diagnostics.step("fake lag delays both directions and replays them in order", () -> {
            Vec3 start = serverPosition(world);
            record(context, false);
            context.runOnClient(mc -> FakeLag.INSTANCE.toggle());
            setLevel(world, 11);
            context.waitTicks(2); // the server sends at most one experience packet per tick
            setLevel(world, 12);
            context.getInput().holdKeyFor(options -> options.keyUp, 10);
            context.waitTicks(10);

            Vec3 walked = clientPosition(context);
            diagnostics.record("fakeLagWalked", walked.distanceTo(start));
            check(walked.distanceTo(start) > 1, "player should walk: " + start + " -> " + walked);
            check(serverPosition(world).equals(start), "server should not see the movement: " + serverPosition(world));
            check(clientLevel(context) == 9, "client level " + clientLevel(context));
            // Fake Lag captures packets before other handlers
            checkLevels(context, List.of());

            context.runOnClient(mc -> FakeLag.INSTANCE.toggle());
            check(clientLevel(context) == 12, "client level after replay " + clientLevel(context));
            checkLevels(context, List.of(11, 12));
            waitForSamePosition(context, world);
            // the server accepted the replayed movement
            check(clientPosition(context).distanceTo(walked) < 1e-6, "position correction: " + walked + " -> " + clientPosition(context));
        });

        diagnostics.step("blink holds movement until it is applied", () -> {
            Vec3 start = serverPosition(world);
            context.runOnClient(mc -> Blink.INSTANCE.enable());
            context.getInput().holdKeyFor(options -> options.keyUp, 10);
            context.waitTicks(10);

            Vec3 walked = clientPosition(context);
            diagnostics.record("blinkWalked", walked.distanceTo(start));
            check(walked.distanceTo(start) > 1, "player should walk: " + start + " -> " + walked);
            check(serverPosition(world).equals(start), "server should not see the movement: " + serverPosition(world));

            context.runOnClient(mc -> Blink.INSTANCE.apply());
            waitForSamePosition(context, world);
            check(clientPosition(context).distanceTo(walked) < 1e-6, "position correction: " + walked + " -> " + clientPosition(context));
        });

        diagnostics.step("no fall modifies movement packets", () -> {
            context.runOnClient(mc -> noFall.update(c -> c.withEnabled(true)));
            float protectedHealth = fall(context, world);
            diagnostics.record("noFallHealth", protectedHealth);
            check(protectedHealth == 20, "health with No Fall " + protectedHealth);

            context.runOnClient(mc -> noFall.update(c -> c.withEnabled(false)));
            float health = fall(context, world);
            diagnostics.record("vanillaHealth", health);
            check(health < 20, "health without No Fall " + health);
        });
    }

    private static void record(ClientGameTestContext context, boolean cancelPackets) {
        context.runOnClient(mc -> {
            levels = new ArrayList<>();
            cancel = cancelPackets;
        });
    }

    private static void checkLevels(ClientGameTestContext context, List<Integer> expected) {
        List<Integer> actual = context.computeOnClient(mc -> List.copyOf(levels));
        check(actual.equals(expected), "expected experience packets " + expected + ", got " + actual);
    }

    private static void setLevel(TestSingleplayerContext world, int level) {
        world.getServer().runCommand("xp set @p " + level + " levels");
    }

    private static int clientLevel(ClientGameTestContext context) {
        return context.computeOnClient(mc -> mc.player.experienceLevel);
    }

    private static Vec3 clientPosition(ClientGameTestContext context) {
        return context.computeOnClient(mc -> mc.player.position());
    }

    private static Vec3 serverPosition(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().position());
    }

    private static void waitForSamePosition(ClientGameTestContext context, TestSingleplayerContext world) {
        Vec3 position = clientPosition(context);
        world.getServer().waitFor(server -> server.getPlayerList().getPlayers().getFirst().position().distanceTo(position) < 1e-6);
        context.waitTicks(5);
    }

    // returns server health after a fall from 10 blocks
    private static float fall(ClientGameTestContext context, TestSingleplayerContext world) {
        Vec3 ground = serverPosition(world);
        world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.3f %.3f %.3f", ground.x, ground.y + 10, ground.z));
        context.waitFor(mc -> mc.player.getY() > ground.y + 5);
        context.waitFor(mc -> mc.player.onGround());
        context.waitTicks(5);
        return world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getHealth());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
