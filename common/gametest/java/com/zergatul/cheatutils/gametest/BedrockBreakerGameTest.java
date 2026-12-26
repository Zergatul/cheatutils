package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.BedrockBreakerConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.BedrockBreaker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bedrock is removed by retracting piston. Retracting piston stays at its own position as moving piston for few ticks,
 * and the module should wait for it before cleaning up.
 */
public class BedrockBreakerGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<BedrockBreakerConfig> settings = BedrockBreaker.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        settings.set(BedrockBreakerConfig.defaults().withReplace(true));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Replace bedrock with netherrack", () -> {
                BlockPos bedrock = context.computeOnClient(mc -> mc.player.blockPosition().east(2).below());
                BlockPos piston = bedrock.above();
                world.getServer().runOnServer(server -> {
                    Inventory inventory = connection.getServerPlayer().getInventory();
                    inventory.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
                    inventory.setItem(1, new ItemStack(Items.PISTON, 16));
                    inventory.setItem(2, new ItemStack(Items.LEVER, 16));
                    inventory.setItem(3, new ItemStack(Items.NETHERRACK, 16));
                    connection.getServerLevel().setBlockAndUpdate(bedrock, Blocks.BEDROCK.defaultBlockState());
                });
                context.waitFor(mc -> mc.level.getBlockState(bedrock).is(Blocks.BEDROCK)
                        && mc.player.getInventory().getItem(3).is(Items.NETHERRACK));

                context.runOnClient(mc -> BedrockBreaker.INSTANCE.processNearby());
                context.waitFor(mc -> BedrockBreaker.INSTANCE.getStatus().startsWith("BREAK_REMAINING"), 100);
                BlockState state = context.computeOnClient(mc -> mc.level.getBlockState(piston));
                if (state.is(Blocks.MOVING_PISTON)) {
                    throw new AssertionError("Cleaning up while piston is still moving: " + state);
                }

                context.waitFor(mc -> BedrockBreaker.INSTANCE.getStatus().equals("INIT"), 100);
                connection.waitForServerboundPackets();
                world.getServer().runOnServer(server -> {
                    BlockState replaced = connection.getServerLevel().getBlockState(bedrock);
                    BlockState remaining = connection.getServerLevel().getBlockState(piston);
                    if (!replaced.is(Blocks.NETHERRACK) || !remaining.isAir()) {
                        throw new AssertionError("bedrock position=" + replaced + ", piston position=" + remaining);
                    }
                });
            });
        }
    }
}
