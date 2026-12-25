package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoHotbarConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AutoHotbar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoHotbarGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<AutoHotbarConfig> settings = AutoHotbar.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        settings.set(AutoHotbarConfig.defaults());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            diagnostics.step("Return the hotbar refill remainder to its source slot", () -> {
                world.getServer().runOnServer(server -> {
                    var inventory = connection.getServerPlayer().getInventory();
                    inventory.setItem(0, new ItemStack(Items.COBBLESTONE, 16));
                    inventory.setItem(9, new ItemStack(Items.COBBLESTONE, 64));
                });
                context.waitFor(mc -> mc.player.getInventory().getItem(0).getCount() == 16
                        && mc.player.getInventory().getItem(9).getCount() == 64);

                try (var recording = diagnostics.startPacketRecording()) {
                    settings.set(AutoHotbarConfig.defaults().withEnabled(true).withRefillSlot1(true));
                    context.waitFor(mc -> mc.player.getInventory().getItem(0).getCount() == 64);
                }
                world.getServer().runOnServer(server -> checkRefill(connection.getServerPlayer()));
                context.runOnClient(mc -> checkRefill(mc.player));
            });

            diagnostics.step("Predict refill of an empty slot", () -> {
                settings.set(AutoHotbarConfig.defaults());
                setSlots(world, connection, new ItemStack(Items.COBBLESTONE, 40), new ItemStack(Items.COBBLESTONE, 64));
                context.waitFor(mc -> mc.player.getInventory().getItem(0).getCount() == 40
                        && mc.player.getInventory().getItem(9).getCount() == 64);
                settings.set(AutoHotbarConfig.defaults().withEnabled(true).withRefillSlot1(true));
                context.waitTicks(2);

                setSlots(world, connection, ItemStack.EMPTY, new ItemStack(Items.COBBLESTONE, 64));
                // checks client state right after the click, before the server can correct it
                context.waitFor(mc -> mc.player.getInventory().getItem(9).isEmpty());
                context.runOnClient(mc -> checkMoved(mc.player));
                context.waitTicks(2);
                context.runOnClient(mc -> checkMoved(mc.player));
                world.getServer().runOnServer(server -> checkMoved(connection.getServerPlayer()));
            });
        }
    }

    private static void setSlots(TestSingleplayerContext world, TestServerConnection connection, ItemStack hotbar, ItemStack source) {
        world.getServer().runOnServer(server -> {
            var inventory = connection.getServerPlayer().getInventory();
            inventory.setItem(0, hotbar);
            inventory.setItem(9, source);
        });
    }

    private static void checkMoved(Player player) {
        ItemStack hotbar = player.getInventory().getItem(0);
        ItemStack source = player.getInventory().getItem(9);
        if (!hotbar.is(Items.COBBLESTONE) || hotbar.getCount() != 64 || !source.isEmpty()) {
            throw new AssertionError(player.getClass().getSimpleName() + " hotbar=" + hotbar + ", source=" + source);
        }
    }

    private static void checkRefill(Player player) {
        ItemStack hotbar = player.getInventory().getItem(0);
        ItemStack source = player.getInventory().getItem(9);
        ItemStack cursor = player.inventoryMenu.getCarried();
        if (!hotbar.is(Items.COBBLESTONE) || hotbar.getCount() != 64
                || !source.is(Items.COBBLESTONE) || source.getCount() != 16 || !cursor.isEmpty()) {
            throw new AssertionError(player.getClass().getSimpleName() + " hotbar=" + hotbar + ", source=" + source + ", cursor=" + cursor);
        }
    }
}
