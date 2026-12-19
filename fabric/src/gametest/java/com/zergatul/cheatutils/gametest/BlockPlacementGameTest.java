package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.BlockAutomationConfig;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.scripting.BlockAutomation;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;

/**
 * The server places blocks with the orientation requested by {@code ItemUseRequest.PlaceBlock}, which Schematica and
 * Block Automation use. Orientation comes from the clicked face, the hit height, and the rotation the server has when
 * item use arrives; horizontal pistons and observers also wait until the server updates the head rotation.
 */
public class BlockPlacementGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<BlockAutomationConfig> settings = BlockAutomation.INSTANCE.getSettings();
        BlockAutomationConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            // in the air, so every clicked face is possible
            BlockPos target = world.getServer().computeOnServer(server -> connection.getServerPlayer().blockPosition().offset(2, 1, 0));
            connection.waitForChunksRender();

            settings.set(BlockAutomationConfig.defaults()
                    .withEnabled(true)
                    .withInteraction(InteractionConfig.defaults().withAttachToAir(true)));
            for (BlockState state : getStates()) {
                diagnostics.step("Place " + state, () -> checkPlacement(context, world, target, state));
            }
        } finally {
            settings.set(previous);
            context.runOnClient(mc -> BlockAutomation.INSTANCE.setScript(null));
        }
    }

    private void checkPlacement(ClientGameTestContext context, TestSingleplayerContext world, BlockPos target, BlockState state) {
        TestServerConnection connection = world.getConnection();
        world.getServer().runOnServer(server -> {
            connection.getServerLevel().setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            // a full stack, because the server doesn't sync a refill to the count it synced last
            connection.getServerPlayer().getInventory().setItem(0, new ItemStack(state.getBlock(), 64));
        });
        context.waitFor(mc -> mc.level.getBlockState(target).isAir() && mc.player.getInventory().getItem(0).is(state.getBlock().asItem()));

        context.runOnClient(mc -> BlockAutomation.INSTANCE.setScript((x, y, z) -> {
            if (target.equals(new BlockPos(x, y, z))) {
                BlockAutomation.INSTANCE.placeBlock(state);
            }
        }));
        world.getServer().waitFor(server -> !connection.getServerLevel().getBlockState(target).isAir(), 100);
        context.runOnClient(mc -> BlockAutomation.INSTANCE.setScript(null));

        BlockState actual = world.getServer().computeOnServer(server -> connection.getServerLevel().getBlockState(target));
        if (actual != state) {
            throw new AssertionError("Expected " + state + ", server placed " + actual);
        }
    }

    private static List<BlockState> getStates() {
        List<BlockState> states = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            states.add(Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, direction));
            states.add(Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, direction));
            states.add(Blocks.END_ROD.defaultBlockState().setValue(BlockStateProperties.FACING, direction));
            if (direction != Direction.UP) {
                states.add(Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, direction));
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            states.add(Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction));
            for (Half half : Half.values()) {
                states.add(Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, direction)
                        .setValue(BlockStateProperties.HALF, half));
            }
        }
        for (Direction.Axis axis : Direction.Axis.values()) {
            states.add(Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, axis));
        }
        states.add(Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
        states.add(Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        return states;
    }
}