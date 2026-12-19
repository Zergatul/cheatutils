package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.blocks.BlockPlacingMethod;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.BlockAutomationConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.gametest.utility.PacketRecording;
import com.zergatul.cheatutils.modules.scripting.BlockAutomation;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A Block Automation script places cobblestone west of the player and then mines it with a pickaxe in survival.
 * Both actions use continuous silent aim, so the player must turn before each of them, and the server confirms both.
 * <p>
 * Inspect {@code packets.log}: rotation packets come before {@code UseItemOn} and its swing.
 * Mining sends {@code START_DESTROY_BLOCK}, swings while the block breaks, and then {@code STOP_DESTROY_BLOCK}.
 */
public class BlockAutomationGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<BlockAutomationConfig> settings = BlockAutomation.INSTANCE.getSettings();
        BlockAutomationConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            BlockPos target = world.getServer().computeOnServer(server -> {
                ServerPlayer player = connection.getServerPlayer();
                player.getInventory().setItem(2, new ItemStack(Items.COBBLESTONE, 16));
                player.getInventory().setItem(3, new ItemStack(Items.DIAMOND_PICKAXE));
                return player.blockPosition().west(2);
            });
            diagnostics.record("target", target);
            connection.waitForChunksRender();

            diagnostics.step("Place and break a block", () -> {
                if (!world.getServer().computeOnServer(server -> connection.getServerLevel().getBlockState(target).isAir())) {
                    throw new AssertionError("Expected air at the target");
                }

                AtomicBoolean placed = new AtomicBoolean();
                context.runOnClient(mc -> BlockAutomation.INSTANCE.setScript((x, y, z) -> {
                    if (x != target.getX() || y != target.getY() || z != target.getZ()) {
                        return;
                    }
                    if (mc.level.getBlockState(target).is(Blocks.COBBLESTONE)) {
                        placed.set(true);
                        BlockAutomation.INSTANCE.breakBlock(stack -> stack.is(Items.DIAMOND_PICKAXE));
                    } else if (!placed.get() && mc.level.getBlockState(target).isAir()) {
                        BlockAutomation.INSTANCE.useItem(stack -> stack.is(Items.COBBLESTONE), BlockPlacingMethod.ANY);
                    }
                }));

                InteractionConfig interaction = InteractionConfig.defaults()
                        .withAimMode(AimMode.CONTINUOUS_SILENT)
                        .withRequiresLineOfSight(true);
                try (PacketRecording recording = diagnostics.startPacketRecording()) {
                    settings.set(BlockAutomationConfig.defaults().withEnabled(true).withInteraction(interaction));
                    world.getServer().waitFor(server -> connection.getServerLevel().getBlockState(target).is(Blocks.COBBLESTONE), 100);
                    diagnostics.log("Server placed the block");
                    // Checked before mining because the player may pick up the dropped block.
                    int cobblestone = world.getServer().computeOnServer(server -> connection.getServerPlayer().getInventory().countItem(Items.COBBLESTONE));
                    diagnostics.record("serverCobblestone", cobblestone);
                    if (cobblestone != 15) {
                        throw new AssertionError("Expected one cobblestone to be used, server has " + cobblestone);
                    }
                    world.getServer().waitFor(server -> connection.getServerLevel().getBlockState(target).isAir(), 200);
                    diagnostics.log("Server broke the block");
                    settings.set(settings.get().withEnabled(false));
                    connection.waitForServerboundPackets();
                }
                diagnostics.snapshot("after-block-automation");
            });
        } finally {
            settings.set(previous);
            context.runOnClient(mc -> BlockAutomation.INSTANCE.setScript(null));
        }
    }
}