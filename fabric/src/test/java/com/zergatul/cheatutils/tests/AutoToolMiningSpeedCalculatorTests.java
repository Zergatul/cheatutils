package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import com.zergatul.cheatutils.tests.utility.ToolTags;
import com.zergatul.cheatutils.utils.AutoToolMiningSpeedCalculator;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AutoToolMiningSpeedCalculatorTests {

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ToolTags.bind();
    }

    @AfterAll
    public static void cleanup() {
        ToolTags.reset();
    }

    @Test
    public void matchesVanillaPlayer() {
        MockPlayer player = new MockPlayer(MockLevel.create(), "Player");
        player.setOnGround(true);
        AutoToolMiningSpeedCalculator calculator = new AutoToolMiningSpeedCalculator(player);
        for (Item item : List.of(Items.WOODEN_PICKAXE, Items.GOLDEN_PICKAXE, Items.NETHERITE_PICKAXE, Items.IRON_SHOVEL, Items.SHEARS, Items.STICK, Items.AIR)) {
            for (int efficiency = 0; efficiency <= 5; efficiency++) {
                ItemStack stack = tool(item, efficiency);
                player.getInventory().setItem(player.getInventory().selected, stack);
                for (Block block : List.of(Blocks.STONE, Blocks.DIAMOND_ORE, Blocks.DIRT, Blocks.WHITE_WOOL)) {
                    assertEquals(
                            player.getDestroySpeed(block.defaultBlockState()),
                            calculator.getMiningSpeed(block.defaultBlockState(), stack),
                            item + " efficiency " + efficiency + " on " + block);
                }
            }
        }
    }

    @Test
    public void efficiencyWorksOnlyWithSuitableTool() {
        assertEquals(34, getSpeed(false, Blocks.STONE, tool(Items.DIAMOND_PICKAXE, 5)));
        assertEquals(1, getSpeed(false, Blocks.DIRT, tool(Items.DIAMOND_PICKAXE, 5)));
    }

    @Test
    public void submergedPenaltyAppliesToEveryItem() {
        assertEquals(1.6, getSpeed(true, Blocks.STONE, tool(Items.DIAMOND_PICKAXE, 0)), 1e-6);
        assertEquals(0.2, getSpeed(true, Blocks.STONE, ItemStack.EMPTY), 1e-6);
    }

    private static double getSpeed(boolean submergedPenalty, Block block, ItemStack item) {
        return new AutoToolMiningSpeedCalculator(submergedPenalty).getMiningSpeed(block.defaultBlockState(), item);
    }

    private static ItemStack tool(Item item, int efficiency) {
        ItemStack stack = new ItemStack(item);
        if (efficiency > 0 && !stack.isEmpty()) {
            stack.enchant(Enchantments.BLOCK_EFFICIENCY, efficiency);
        }
        return stack;
    }
}