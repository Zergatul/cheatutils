package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoToolConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AutoTool;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Checks that Auto Tool switches tools while a block is already being destroyed.
 * The player starts mining obsidian with an empty hand and Auto Tool disabled, then Auto Tool is enabled.
 * The {@code continueDestroyBlock} hook in {@code MixinMultiPlayerGameMode} must select the diamond pickaxe and
 * restart destroying, so the block breaks in about 188 ticks and the server sees the pickaxe.
 * {@code packets.log} should show {@code SetCarriedItem slot=1}, {@code ABORT_DESTROY_BLOCK} and a new
 * {@code START_DESTROY_BLOCK} right after Auto Tool is enabled.
 */
public class AutoToolContinueDestroyGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<AutoToolConfig> settings = AutoTool.INSTANCE.getSettings();
        AutoToolConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();

            BlockPos target = world.getServer().computeOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                player.getInventory().setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
                BlockPos pos = player.blockPosition().south(2);
                player.level().setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
                return pos;
            });

            diagnostics.step("prepare", () -> {
                context.runOnClient(mc -> settings.set(AutoToolConfig.defaults()));
                context.getInput().lookAt(target);
                context.waitFor(mc -> mc.hitResult instanceof BlockHitResult hit
                        && hit.getBlockPos().equals(target)
                        && mc.player.getInventory().getItem(1).getItem() == Items.DIAMOND_PICKAXE
                        && mc.player.getInventory().getSelectedSlot() == 0, 100);
            });

            diagnostics.step("enable during destroy selects pickaxe", () -> {
                try (var recording = diagnostics.startPacketRecording()) {
                    context.getInput().holdKey(options -> options.keyAttack);
                    try {
                        context.waitTicks(10);
                        if (context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) != 0) {
                            throw new AssertionError("Auto Tool changed the slot while disabled");
                        }
                        context.runOnClient(mc -> settings.update(c -> c.withEnabled(true)));
                        context.waitTicks(2);
                        int slot = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
                        diagnostics.record("slotAfterEnable", slot);
                        if (slot != 1) {
                            throw new AssertionError("Auto Tool did not switch to the pickaxe during destroy, slot " + slot);
                        }

                        // 188 ticks with a diamond pickaxe, about 5000 with an empty hand
                        context.waitFor(mc -> mc.level.getBlockState(target).isAir(), 300);
                        world.getServer().waitFor(server -> server.overworld().getBlockState(target).isAir());
                    } finally {
                        context.getInput().releaseKey(options -> options.keyAttack);
                    }
                    world.getConnection().waitForServerboundPackets();
                }
                Item serverItem = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getMainHandItem().getItem());
                if (serverItem != Items.DIAMOND_PICKAXE) {
                    throw new AssertionError("Server main hand is " + serverItem);
                }
            });
        } finally {
            context.runOnClient(mc -> settings.set(previous));
        }
    }
}