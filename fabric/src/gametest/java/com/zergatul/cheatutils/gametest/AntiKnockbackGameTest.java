package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.Movement;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Anti-Knockback in Movement Hack ignores explosion knockback. Before 26.x the server sends it inside the explosion
 * packet, not as a motion packet. The player has Resistance V, so the explosion doesn't hurt.
 */
public class AntiKnockbackGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<MovementHackConfig> settings = Movement.INSTANCE.getSettings();
        MovementHackConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            Vec3 start = world.getServer().computeOnServer(server -> {
                ServerPlayer player = connection.getServerPlayer();
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 60, 4));
                return player.position();
            });

            diagnostics.step("Explosion pushes the player without Anti-Knockback", () -> {
                settings.set(MovementHackConfig.defaults());
                double distance = explode(context, world, diagnostics, start, "without-anti-knockback");
                if (distance < 0.5) {
                    throw new AssertionError("Explosion didn't push the player: " + distance);
                }
            });

            diagnostics.step("Explosion doesn't push the player with Anti-Knockback", () -> {
                settings.set(MovementHackConfig.defaults().withAntiKnockback(true));
                double distance = explode(context, world, diagnostics, start, "with-anti-knockback");
                if (distance > 1e-3) {
                    throw new AssertionError("Explosion pushed the player: " + distance);
                }
            });
        } finally {
            settings.set(previous);
        }
    }

    /** @return horizontal distance the player moved after an explosion 2 blocks east */
    private static double explode(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, Vec3 start, String name) {
        TestServerConnection connection = world.getConnection();
        world.getServer().runOnServer(server -> connection.getServerPlayer().connection.teleport(start.x, start.y, start.z, 0, 0));
        context.waitFor(mc -> mc.player.position().distanceTo(start) < 1e-3
                && mc.player.onGround()
                && mc.player.getDeltaMovement().horizontalDistanceSqr() == 0);

        try (var recording = diagnostics.startPacketRecording()) {
            world.getServer().runOnServer(server -> connection.getServerLevel().explode(
                    null, start.x + 2, start.y, start.z, 4, Level.ExplosionInteraction.NONE));
            connection.waitForClientboundPackets();
        }
        context.waitFor(mc -> mc.player.onGround() && mc.player.getDeltaMovement().horizontalDistanceSqr() == 0);

        double distance = context.computeOnClient(mc -> mc.player.position().subtract(start).horizontalDistance());
        diagnostics.record(name + "-distance", distance);
        return distance;
    }
}