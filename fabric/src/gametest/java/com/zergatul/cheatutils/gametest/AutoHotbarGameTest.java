package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoHotbarConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AutoHotbar;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoHotbarGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<AutoHotbarConfig> settings = AutoHotbar.INSTANCE.getSettings();
        AutoHotbarConfig previous = settings.get();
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
                    connection.waitForServerboundPackets();
                }
                world.getServer().runOnServer(server -> checkRefill(connection.getServerPlayer()));
                context.runOnClient(mc -> checkRefill(mc.player));
            });
        } finally {
            settings.set(previous);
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
