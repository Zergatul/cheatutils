package com.zergatul.cheatutils.clienttest.itemuse;

import com.zergatul.cheatutils.blocks.itemuse.ItemSource;
import com.zergatul.cheatutils.blocks.itemuse.ItemUsePlanner;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequest;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.clienttest.ClientTestEnvironment;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Planner offers only targets server accepts, otherwise calculator keeps clicking the same position. */
public class ItemUsePlannerTests {

    @BeforeAll
    public static void init() {
        ClientTestEnvironment.minecraft();
    }

    /** Clicked block is inside build height, but block above it would be outside. */
    @Test
    public void placementAboveMaxHeightIsImpossible() {
        ClientWorld world = ClientWorld.create(1);
        int top = world.level().getMaxY();
        world.setBlock(0, top, 0, Blocks.STONE);
        world.player().snapTo(2.5, top + 1, 0.5);
        ItemUsePlanner planner = createPlanner(world);

        assertEquals(List.of(), planner.plan(new BlockPos(0, top + 1, 0), place()));
        // the same block clicked on the side
        assertEquals(List.of(new BlockPos(0, top, 0)), getClicked(planner.plan(new BlockPos(1, top, 0), place())));
    }

    /** Clicked block is inside build height, but block below it would be outside. */
    @Test
    public void placementBelowMinHeightIsImpossible() {
        ClientWorld world = ClientWorld.create(1);
        int bottom = world.level().getMinY();
        world.setBlock(0, bottom, 0, Blocks.STONE);
        world.player().snapTo(2.5, bottom, 0.5);
        ItemUsePlanner planner = createPlanner(world);

        assertEquals(List.of(), planner.plan(new BlockPos(0, bottom - 1, 0), place()));
        // the same block clicked on the side
        assertEquals(List.of(new BlockPos(0, bottom, 0)), getClicked(planner.plan(new BlockPos(1, bottom, 0), place())));
    }

    /** Client doesn't send item use or start breaking when clicked block is outside world border. */
    @Test
    public void clickedBlockMustBeInsideWorldBorder() {
        ClientWorld world = ClientWorld.create(1);
        // blocks with x from -5 to 4 are inside
        world.level().getWorldBorder().setSize(10);
        int y = ClientWorld.DEFAULT_Y;
        BlockPos inside = new BlockPos(4, y - 1, 0);
        BlockPos outside = new BlockPos(5, y - 1, 0);
        world.setBlock(inside.getX(), inside.getY(), inside.getZ(), Blocks.OBSIDIAN);
        world.setBlock(outside.getX(), outside.getY(), outside.getZ(), Blocks.OBSIDIAN);
        // second support for placement above the inside block
        world.setBlock(5, y, 0, Blocks.STONE);
        world.player().snapTo(2.5, y, 0.5);
        ItemUsePlanner planner = createPlanner(world);

        assertFalse(planner.plan(inside, use()).isEmpty());
        assertEquals(List.of(), planner.plan(outside, use()));
        assertFalse(planner.plan(inside, breakBlock()).isEmpty());
        assertEquals(List.of(), planner.plan(outside, breakBlock()));
        assertEquals(List.of(inside), getClicked(planner.plan(inside.above(), place())));
    }

    private static ItemUsePlanner createPlanner(ClientWorld world) {
        InteractionConfig config = InteractionConfig.defaults()
                .withRangeMode(RangeMode.STATIC)
                .withStaticRange(4.5)
                .withAttachToAir(false);
        return new ItemUsePlanner(world.level(), world.player(), config);
    }

    // registries are not ready before init
    private static ItemUseRequest place() {
        return ItemUseRequest.PlaceBlock.of(Blocks.STONE.defaultBlockState());
    }

    private static ItemUseRequest use() {
        return new ItemUseRequest.UseOnBlock(ItemSource.item(Items.END_CRYSTAL));
    }

    private static ItemUseRequest breakBlock() {
        return new ItemUseRequest.BreakBlock(new ItemSource.AutoTool());
    }

    private static List<BlockPos> getClicked(List<ItemUseTarget> targets) {
        return targets.stream().map(ItemUseTarget::clicked).toList();
    }
}