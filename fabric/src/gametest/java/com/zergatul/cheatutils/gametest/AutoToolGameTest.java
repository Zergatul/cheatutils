package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoToolConfig;
import com.zergatul.cheatutils.modules.automation.AutoTool;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.apache.logging.log4j.LogManager;

public class AutoToolGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        SettingHandle<AutoToolConfig> settings = AutoTool.INSTANCE.getSettings();
        AutoToolConfig previous = settings.get();
        settings.set(AutoToolConfig.defaults().withEnabled(true));
        try {
            TestWorldSave save;
            BlockPos target;
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                save = world.getWorldSave();
                target = world.getServer().computeOnServer(_ -> {
                    ServerPlayer player = world.getConnection().getServerPlayer();
                    player.getInventory().setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
                    BlockPos pos = player.blockPosition().south(3);
                    player.level().setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
                    return pos;
                });
                checkToolSelection(context, world, target);
                world.getConnection().waitForChunksRender();
                context.takeScreenshot("auto-tool");
            }

            try (TestSingleplayerContext world = save.open()) {
                checkToolSelection(context, world, target);
            }
            LogManager.getLogger(AutoToolGameTest.class).info("Verified Auto Tool on client and server before and after rejoining.");
        } finally {
            settings.set(previous);
        }
    }

    private void checkToolSelection(ClientGameTestContext context, TestSingleplayerContext world, BlockPos target) {
        TestServerConnection connection = world.getConnection();
        TestInput input = context.getInput();
        // The previous session may have saved the pickaxe as the selected item.
        input.pressKey(options -> options.keyHotbarSlots[0]);
        input.lookAt(target);
        context.waitFor(mc -> mc.hitResult instanceof BlockHitResult hit
                && hit.getBlockPos().equals(target)
                && mc.level.getBlockState(target).getBlock() == Blocks.OBSIDIAN
                && mc.player.getInventory().getItem(1).getItem() == Items.DIAMOND_PICKAXE);
        if (!context.computeOnClient(mc -> mc.player.getMainHandItem().isEmpty())) {
            throw new AssertionError("Expected an empty hand before mining");
        }
        world.getServer().waitFor(_ -> connection.getServerPlayer().getMainHandItem().isEmpty());

        input.pressKey(options -> options.keyAttack);
        if (context.computeOnClient(mc -> mc.player.getMainHandItem().getItem()) != Items.DIAMOND_PICKAXE) {
            throw new AssertionError("Auto Tool did not select the pickaxe");
        }
        connection.waitForServerboundPackets();
        if (world.getServer().computeOnServer(_ -> connection.getServerPlayer().getMainHandItem().getItem()) != Items.DIAMOND_PICKAXE) {
            throw new AssertionError("Server did not receive the tool change");
        }
    }
}