package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;
import com.zergatul.cheatutils.configs.modules.TridentHackConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.Movement;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/**
 * Anti-Push in Movement Hack stops entity collisions from moving the player, but doesn't block other pushes like
 * riptide launch.
 */
public class AntiPushGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<MovementHackConfig> movementSettings = Movement.INSTANCE.getSettings();
        SettingHandle<TridentHackConfig> tridentSettings = Settings.get(TridentHackConfig.class);
        MovementHackConfig previousMovement = movementSettings.get();
        TridentHackConfig previousTrident = tridentSettings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            Vec3 start = world.getServer().computeOnServer(server -> connection.getServerPlayer().position());

            diagnostics.step("Cow pushes the player without Anti-Push", () -> {
                movementSettings.set(MovementHackConfig.defaults());
                double distance = pushByCow(context, world, diagnostics, start, "without-anti-push");
                if (distance < 0.1) {
                    throw new AssertionError("Cow didn't push the player: " + distance);
                }
            });

            diagnostics.step("Cow doesn't push the player with Anti-Push", () -> {
                movementSettings.set(MovementHackConfig.defaults().withAntiPush(true));
                double distance = pushByCow(context, world, diagnostics, start, "with-anti-push");
                if (distance > 1e-3) {
                    throw new AssertionError("Cow pushed the player: " + distance);
                }
            });

            diagnostics.step("Riptide launches the player with Anti-Push", () -> {
                movementSettings.set(MovementHackConfig.defaults().withAntiPush(true));
                tridentSettings.set(TridentHackConfig.defaults().withEnabled(true).withAllowOutOfWater(true));
                world.getServer().runOnServer(server -> {
                    ServerPlayer player = connection.getServerPlayer();
                    ItemStack trident = new ItemStack(Items.TRIDENT);
                    trident.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.RIPTIDE), 3);
                    player.getInventory().setItem(player.getInventory().getSelectedSlot(), trident);
                    player.connection.teleport(start.x, start.y, start.z, 0, 0);
                });
                context.waitFor(mc -> mc.player.getMainHandItem().getItem() == Items.TRIDENT
                        && mc.player.position().distanceTo(start) < 1e-3
                        && mc.player.onGround());
                context.getInput().lookAt(0, 0);

                context.getInput().holdKeyFor(options -> options.keyUse, 15);
                // release is handled in the next tick, before that the player still stands at the start
                context.waitFor(mc -> !mc.player.isUsingItem());
                context.waitFor(mc -> mc.player.onGround()
                        && !mc.player.isAutoSpinAttack()
                        && mc.player.getDeltaMovement().horizontalDistanceSqr() == 0);

                double distance = context.computeOnClient(mc -> mc.player.position().subtract(start).horizontalDistance());
                diagnostics.record("riptide-distance", distance);
                if (distance < 5) {
                    throw new AssertionError("Player wasn't launched: " + distance);
                }
            });
        } finally {
            movementSettings.set(previousMovement);
            tridentSettings.set(previousTrident);
        }
    }

    /** @return horizontal distance the player moved while standing inside a cow */
    private static double pushByCow(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, Vec3 start, String name) {
        TestServerConnection connection = world.getConnection();
        int cowId = world.getServer().computeOnServer(server -> {
            ServerPlayer player = connection.getServerPlayer();
            player.connection.teleport(start.x, start.y, start.z, 0, 0);
            Cow cow = EntityTypes.COW.create(connection.getServerLevel(), EntitySpawnReason.COMMAND);
            cow.setNoAi(true);
            cow.setPos(start.add(0.3, 0, 0));
            connection.getServerLevel().addFreshEntity(cow);
            return cow.getId();
        });
        context.waitFor(mc -> mc.level.getEntity(cowId) != null && mc.player.position().distanceTo(start) < 1e-3);

        context.waitTicks(20);
        double distance = context.computeOnClient(mc -> mc.player.position().subtract(start).horizontalDistance());
        diagnostics.record(name + "-distance", distance);

        world.getServer().runOnServer(server -> connection.getServerLevel().getEntity(cowId).discard());
        context.waitFor(mc -> mc.level.getEntity(cowId) == null);
        return distance;
    }
}