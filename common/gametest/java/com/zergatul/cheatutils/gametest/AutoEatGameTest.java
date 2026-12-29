package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoEatConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AutoEat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Disabling Auto Eat stops eating. With an opened screen vanilla doesn't check the use key, so only the module can
 * release the item.
 */
public class AutoEatGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<AutoEatConfig> settings = AutoEat.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        settings.set(AutoEatConfig.defaults());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Disabling the module stops eating", () -> {
                world.getServer().runOnServer(server -> {
                    ServerPlayer player = connection.getServerPlayer();
                    player.getFoodData().setFoodLevel(10);
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.APPLE, 16));
                });
                context.waitFor(mc -> mc.player.getOffhandItem().is(Items.APPLE) && mc.player.getFoodData().needsFood());
                context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
                settings.set(AutoEatConfig.defaults().withEnabled(true));
                context.waitFor(mc -> mc.player.isUsingItem());
                world.getServer().waitFor(server -> connection.getServerPlayer().isUsingItem());

                settings.set(AutoEatConfig.defaults());
                context.waitTicks(3);
                if (context.computeOnClient(mc -> mc.player.isUsingItem())) {
                    throw new AssertionError("Player is still eating");
                }
                connection.waitForServerboundPackets();
                world.getServer().runOnServer(server -> {
                    ServerPlayer player = connection.getServerPlayer();
                    if (player.isUsingItem() || player.getOffhandItem().getCount() != 16) {
                        throw new AssertionError("Server: using=" + player.isUsingItem() + ", item=" + player.getOffhandItem());
                    }
                });
            });
        }
    }
}
