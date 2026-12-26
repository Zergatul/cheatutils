package com.zergatul.cheatutils.tests;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.zergatul.cheatutils.configs.adapters.ImmutableConfigAdapterFactory;
import com.zergatul.cheatutils.configs.modules.AutoToolConfig;
import com.zergatul.cheatutils.modules.automation.AutoTool;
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
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AutoToolTests {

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
    public void harvestableToolBeatsFasterUnsuitableTool() throws Exception {
        ItemStack gold = tool(Items.GOLDEN_PICKAXE);
        ItemStack diamond = tool(Items.DIAMOND_PICKAXE);

        assertSame(diamond, select(Blocks.DIAMOND_ORE, gold, diamond));
        assertSame(diamond, select(Blocks.DIAMOND_ORE, diamond, gold));
    }

    @Test
    public void harvestabilityWinsEvenAfterWrongToolPenalty() throws Exception {
        ItemStack unsuitable = tool(Items.GOLDEN_PICKAXE, 10);
        ItemStack suitable = tool(Items.IRON_PICKAXE);

        assertSame(suitable, select(Blocks.DIAMOND_ORE, unsuitable, suitable));
        assertSame(suitable, select(Blocks.DIAMOND_ORE, suitable, unsuitable));
    }

    @Test
    public void speedPriorityStillAccountsForWrongToolPenalty() throws Exception {
        AutoToolConfig config = AutoToolConfig.defaults();
        config = config.withPriority(AutoToolConfig.PRIORITY_SPEED);
        ItemStack gold = tool(Items.GOLDEN_PICKAXE);
        ItemStack diamond = tool(Items.DIAMOND_PICKAXE);

        assertSame(diamond, select(config, Blocks.DIAMOND_ORE, gold, diamond));
        assertSame(diamond, select(config, Blocks.DIAMOND_ORE, diamond, gold));
    }

    @Test
    public void speedPriorityAllowsFasterUnsuitableTool() throws Exception {
        AutoToolConfig config = AutoToolConfig.defaults();
        config = config.withPriority(AutoToolConfig.PRIORITY_SPEED);
        ItemStack goldEfficiencyFive = tool(Items.GOLDEN_PICKAXE, 5);
        ItemStack iron = tool(Items.IRON_PICKAXE);

        assertSame(goldEfficiencyFive, select(config, Blocks.DIAMOND_ORE, goldEfficiencyFive, iron));
        assertSame(goldEfficiencyFive, select(config, Blocks.DIAMOND_ORE, iron, goldEfficiencyFive));
        config = config.withPriority(AutoToolConfig.PRIORITY_DROP);
        assertSame(iron, select(config, Blocks.DIAMOND_ORE, goldEfficiencyFive, iron));
    }

    @Test
    public void priorityDefaultsAndSerialization() {
        Gson gson = new GsonBuilder()
                .registerTypeAdapterFactory(new ImmutableConfigAdapterFactory())
                .create();
        AutoToolConfig config = gson.fromJson("{\"mode\":\"HOTBAR\"}", AutoToolConfig.class);
        assertEquals(AutoToolConfig.PRIORITY_DROP, config.priority());

        config = config.withPriority(AutoToolConfig.PRIORITY_SPEED);
        AutoToolConfig loaded = gson.fromJson(gson.toJson(config), AutoToolConfig.class);
        assertEquals(AutoToolConfig.PRIORITY_SPEED, loaded.priority());
    }

    @Test
    public void invalidPriorityFallsBackToDropPriority() {
        AutoToolConfig config = AutoToolConfig.defaults();
        config = config.withPriority(null);
        assertEquals(AutoToolConfig.PRIORITY_DROP, config.priority());

        config = config.withPriority("INVALID");
        assertEquals(AutoToolConfig.PRIORITY_DROP, config.priority());
    }

    @Test
    public void fastestHarvestableToolWins() throws Exception {
        ItemStack iron = tool(Items.IRON_PICKAXE);
        ItemStack diamond = tool(Items.DIAMOND_PICKAXE);

        assertSame(diamond, select(Blocks.DIAMOND_ORE, iron, diamond));
    }

    @Test
    public void blocksWithoutToolRequirementUseSpeed() throws Exception {
        ItemStack slower = tool(Items.STONE_SHOVEL);
        ItemStack faster = tool(Items.DIAMOND_SHOVEL);

        assertFalse(Blocks.DIRT.defaultBlockState().requiresCorrectToolForDrops());
        assertSame(faster, select(Blocks.DIRT, slower, faster));
    }

    @Test
    public void fastestUnsuitableToolIsFallback() throws Exception {
        ItemStack slower = tool(Items.STONE_PICKAXE);
        ItemStack faster = tool(Items.GOLDEN_PICKAXE);

        assertSame(faster, select(Blocks.DIAMOND_ORE, slower, faster));
    }

    @Test
    public void lowDurabilityHarvestableToolIsExcluded() throws Exception {
        ItemStack unsuitable = tool(Items.GOLDEN_PICKAXE);
        ItemStack worn = tool(Items.DIAMOND_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 9);

        assertSame(unsuitable, select(Blocks.DIAMOND_ORE, worn, unsuitable));
    }

    @Test
    public void equalSpeedStillPreservesExistingPreferences() throws Exception {
        ItemStack first = tool(Items.DIAMOND_PICKAXE);
        ItemStack second = tool(Items.DIAMOND_PICKAXE);
        assertSame(first, select(Blocks.DIAMOND_ORE, first, second));

        ItemStack damageable = tool(Items.DIAMOND_PICKAXE);
        ItemStack empty = ItemStack.EMPTY;
        assertSame(empty, select(Blocks.DIRT, damageable, empty));
    }

    @Test
    public void efficiencyChangesToolSelection() throws Exception {
        ItemStack enchanted = tool(Items.IRON_PICKAXE, 3);
        ItemStack ordinary = tool(Items.DIAMOND_PICKAXE);

        assertSame(enchanted, select(Blocks.DIAMOND_ORE, ordinary, enchanted));
    }

    private static ItemStack tool(Item item) {
        return new ItemStack(item);
    }

    private static ItemStack tool(Item item, int efficiency) {
        ItemStack stack = tool(item);
        stack.enchant(Enchantments.BLOCK_EFFICIENCY, efficiency);
        return stack;
    }

    private static ItemStack select(Block block, ItemStack... stacks) throws Exception {
        return select(AutoToolConfig.defaults(), block, stacks);
    }

    private static ItemStack select(AutoToolConfig config, Block block, ItemStack... stacks) throws Exception {
        Class<?> entryClass = Class.forName(AutoTool.class.getName() + "$InventoryEntry");
        var constructor = entryClass.getDeclaredConstructor(int.class, ItemStack.class);
        constructor.setAccessible(true);
        List<Object> entries = new ArrayList<>();
        for (int i = 0; i < stacks.length; i++) {
            entries.add(constructor.newInstance(i, stacks[i]));
        }

        var findBest = AutoTool.class.getDeclaredMethod(
                "findBest", AutoToolConfig.class, List.class, BlockState.class, AutoToolMiningSpeedCalculator.class);
        findBest.setAccessible(true);
        AutoToolMiningSpeedCalculator calculator = new AutoToolMiningSpeedCalculator(false);
        Object selected = findBest.invoke(AutoTool.INSTANCE, config, entries, block.defaultBlockState(), calculator);
        if (selected == null) {
            return null;
        }
        var item = entryClass.getDeclaredMethod("item");
        item.setAccessible(true);
        return (ItemStack) item.invoke(selected);
    }
}