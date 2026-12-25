package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.ScaffoldConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.Scaffold;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Blocks from the inventory should go to the slot used for placing, not to the slot selected by the player. */
public class ScaffoldGameTest implements ClientGameTest {

    private static final int SELECTED_SLOT = 0;
    private static final int BLOCKS_SLOT = 3;
    private static final int INVENTORY_SLOT = 9;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<ScaffoldConfig> settings = Scaffold.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        settings.set(ScaffoldConfig.defaults());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Refill emptied slot and keep selected slot", () -> {
                BlockPos below = context.computeOnClient(mc -> mc.player.blockPosition().below());
                world.getServer().runOnServer(server -> {
                    connection.getServerPlayer().setNoGravity(true); // stay above the removed block
                    Inventory inventory = connection.getServerPlayer().getInventory();
                    inventory.setItem(SELECTED_SLOT, new ItemStack(Items.IRON_SWORD));
                    inventory.setItem(BLOCKS_SLOT, new ItemStack(Items.COBBLESTONE, 1));
                    inventory.setItem(INVENTORY_SLOT, new ItemStack(Items.COBBLESTONE, 64));
                });
                context.waitFor(mc -> mc.player.isNoGravity() && mc.player.getInventory().getItem(INVENTORY_SLOT).getCount() == 64);
                context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(SELECTED_SLOT));
                context.waitTicks(2);

                settings.set(ScaffoldConfig.defaults()
                        .withEnabled(true)
                        .withKeepSelectedSlot(true)
                        .withReplaceBlocksFromInventory(true));
                world.getServer().runOnServer(server ->
                        connection.getServerLevel().setBlockAndUpdate(below, Blocks.AIR.defaultBlockState()));
                context.waitFor(mc -> mc.level.getBlockState(below).is(Blocks.COBBLESTONE));
                context.waitTicks(5);

                context.runOnClient(mc -> checkInventory(mc.player));
                world.getServer().runOnServer(server -> {
                    checkInventory(connection.getServerPlayer());
                    if (!connection.getServerLevel().getBlockState(below).is(Blocks.COBBLESTONE)) {
                        throw new AssertionError("Block is not placed on the server");
                    }
                });
                int selected = context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
                if (selected != SELECTED_SLOT) {
                    throw new AssertionError("Selected slot changed to " + selected);
                }
            });
        }
    }

    private static void checkInventory(Player player) {
        ItemStack selected = player.getInventory().getItem(SELECTED_SLOT);
        ItemStack blocks = player.getInventory().getItem(BLOCKS_SLOT);
        ItemStack source = player.getInventory().getItem(INVENTORY_SLOT);
        if (!selected.is(Items.IRON_SWORD) || !blocks.is(Items.COBBLESTONE) || blocks.getCount() != 64 || !source.isEmpty()) {
            throw new AssertionError(player.getClass().getSimpleName() + " selected=" + selected + ", blocks=" + blocks + ", source=" + source);
        }
    }
}
