package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.ElytraBounce;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Player glides down with elytra. Without Elytra Bounce the player stays on the ground after landing. With Elytra
 * Bounce the player jumps and starts gliding again without any input.
 */
public class ElytraBounceGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        boolean previous = ElytraBounce.INSTANCE.isEnabled();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            Vec3 start = world.getServer().computeOnServer(server -> {
                connection.getServerPlayer().setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
                return connection.getServerPlayer().position();
            });
            context.waitFor(mc -> mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA);
            connection.waitForChunksRender();

            diagnostics.step("Player stays on the ground without Elytra Bounce", () -> {
                ElytraBounce.INSTANCE.disable();
                glideToGround(context, world, start);
                context.waitTicks(20);
                diagnostics.snapshot("disabled-after-landing");
                if (context.computeOnClient(mc -> mc.player.isFallFlying() || !mc.player.onGround())) {
                    throw new AssertionError("Player left the ground without Elytra Bounce");
                }
            });

            diagnostics.step("Player bounces back into gliding with Elytra Bounce", () -> {
                ElytraBounce.INSTANCE.enable();
                glideToGround(context, world, start);
                // first jump, one tick delay and second jump, all configured as 1 tick
                // fall flying flag from the server may still be set on landing, so wait for gliding above the ground
                context.waitFor(mc -> mc.player.isFallFlying() && !mc.player.onGround() && mc.player.getY() > start.y + 0.3, 20);
                diagnostics.snapshot("enabled-after-bounce");
                ElytraBounce.INSTANCE.disable();
                context.waitFor(mc -> mc.player.onGround() && !mc.player.isFallFlying());
            });
        } finally {
            if (previous) {
                ElytraBounce.INSTANCE.enable();
            } else {
                ElytraBounce.INSTANCE.disable();
            }
        }
    }

    /** Ends on the first tick when the player is on the ground after gliding */
    private static void glideToGround(ClientGameTestContext context, TestSingleplayerContext world, Vec3 start) {
        TestServerConnection connection = world.getConnection();
        world.getServer().runOnServer(server -> connection.getServerPlayer().connection.teleport(start.x, start.y + 8, start.z, 0, 45));
        context.waitFor(mc -> mc.player.position().distanceTo(start.add(0, 8, 0)) < 1);
        context.getInput().lookAt(0, 45);
        context.waitFor(mc -> mc.player.getDeltaMovement().y < -0.1);
        // pressKey releases the key before the tick, jump is read from the key state, not from clicks
        context.getInput().holdKeyFor(options -> options.keyJump, 1);
        context.waitFor(mc -> mc.player.isFallFlying());
        context.waitFor(mc -> mc.player.onGround());
    }
}