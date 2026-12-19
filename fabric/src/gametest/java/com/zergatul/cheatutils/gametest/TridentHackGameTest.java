package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.TridentHackConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/**
 * Riptide trident used on dry land. Without the hack the trident can't be used. With the hack the player is launched,
 * and boost multiplies the launch speed. Player looks horizontally, so the vertical part of the flight is the same and
 * the distance grows with boost.
 * In singleplayer the integrated server shares the hack, multiplayer servers may correct the position.
 */
public class TridentHackGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<TridentHackConfig> settings = Settings.get(TridentHackConfig.class);
        TridentHackConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            Vec3 start = world.getServer().computeOnServer(server -> {
                ServerPlayer player = connection.getServerPlayer();
                ItemStack trident = new ItemStack(Items.TRIDENT);
                trident.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.RIPTIDE), 3);
                player.getInventory().setItem(player.getInventory().getSelectedSlot(), trident);
                return player.position();
            });
            context.waitFor(mc -> mc.player.getMainHandItem().getItem() == Items.TRIDENT && mc.player.getMainHandItem().isEnchanted());

            diagnostics.step("Riptide doesn't work on land when disabled", () -> {
                settings.set(TridentHackConfig.defaults());
                double distance = launch(context, world, diagnostics, start, "disabled");
                if (distance > 0.1) {
                    throw new AssertionError("Player moved without the hack: " + distance);
                }
            });

            double[] baseDistance = new double[1];
            diagnostics.step("Riptide works on land with Allow Out of Water", () -> {
                settings.set(TridentHackConfig.defaults().withEnabled(true).withAllowOutOfWater(true));
                baseDistance[0] = launch(context, world, diagnostics, start, "boost-1");
                if (baseDistance[0] < 5) {
                    throw new AssertionError("Player wasn't launched: " + baseDistance[0]);
                }
            });

            diagnostics.step("Boost multiplies launch speed", () -> {
                settings.set(TridentHackConfig.defaults().withEnabled(true).withAllowOutOfWater(true).withBoost(2));
                double distance = launch(context, world, diagnostics, start, "boost-2");
                double ratio = distance / baseDistance[0];
                diagnostics.record("ratio", ratio);
                if (ratio < 1.8 || ratio > 2.2) {
                    throw new AssertionError("Expected about twice the distance, ratio=" + ratio);
                }
            });
        } finally {
            settings.set(previous);
        }
    }

    /** @return horizontal distance traveled after releasing the trident */
    private static double launch(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, Vec3 start, String name) {
        TestServerConnection connection = world.getConnection();
        world.getServer().runOnServer(server -> connection.getServerPlayer().connection.teleport(start.x, start.y, start.z, 0, 0));
        context.waitFor(mc -> mc.player.position().distanceTo(start) < 1e-3 && mc.player.onGround() && !mc.player.isAutoSpinAttack());
        context.getInput().lookAt(0, 0);

        context.getInput().holdKeyFor(options -> options.keyUse, 15);
        // release is handled in the next tick, before that the player still stands at the start
        context.waitFor(mc -> !mc.player.isUsingItem());
        context.waitFor(mc -> mc.player.onGround()
                && !mc.player.isAutoSpinAttack()
                && mc.player.getDeltaMovement().horizontalDistanceSqr() == 0);

        Vec3 end = context.computeOnClient(mc -> mc.player.position());
        double distance = end.subtract(start).horizontalDistance();
        diagnostics.record(name + "-distance", distance);
        return distance;
    }
}