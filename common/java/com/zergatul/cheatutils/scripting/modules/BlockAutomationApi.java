package com.zergatul.cheatutils.scripting.modules;

import com.zergatul.cheatutils.blocks.itemuse.ItemSource;
import com.zergatul.cheatutils.common.RegistryExtensions;
import com.zergatul.cheatutils.configs.modules.BlockAutomationConfig;
import com.zergatul.cheatutils.modules.scripting.BlockAutomation;
import com.zergatul.cheatutils.scripting.ApiType;
import com.zergatul.cheatutils.scripting.ApiVisibility;
import com.zergatul.cheatutils.scripting.ItemStackPredicate;
import com.zergatul.cheatutils.scripting.types.BlockPlacingMethodWrapper;
import com.zergatul.cheatutils.scripting.types.BlockStateWrapper;
import com.zergatul.cheatutils.scripting.types.ItemStackWrapper;
import com.zergatul.scripting.MethodDescription;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Methods called from Block Automation script tell module what to do at current coordinates. If script calls several
 * of them for the same position, the last call wins.
 */
@SuppressWarnings("unused")
public class BlockAutomationApi extends SettingHandleApi<BlockAutomationConfig> {

    public BlockAutomationApi() {
        super(BlockAutomation.INSTANCE.getSettings());
    }

    @MethodDescription("""
            Uses specified item from your inventory at current coordinates
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useItem(String itemId) {
        useItem(itemId, BlockPlacingMethodWrapper.ANY);
    }

    @MethodDescription("""
            Uses specified item from your inventory at current coordinates, method specifies how block is placed
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useItem(String itemId, BlockPlacingMethodWrapper method) {
        Item item = RegistryExtensions.safeParseNoDefault(BuiltInRegistries.ITEM, itemId);
        if (item != null) {
            BlockAutomation.INSTANCE.useItem(stack -> stack.is(item), method.getMethod());
        }
    }

    @MethodDescription("""
            Uses first item from your inventory that matches predicate at current coordinates
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useItem(ItemStackPredicate predicate, BlockPlacingMethodWrapper method) {
        BlockAutomation.INSTANCE.useItem(stack -> predicate.test(new ItemStackWrapper(stack)), method.getMethod());
    }

    @MethodDescription("Uses the main-hand item at current coordinates")
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useWithMainHand() {
        useWithMainHand(BlockPlacingMethodWrapper.ANY);
    }

    @MethodDescription("Uses the main-hand item at current coordinates, method specifies how block is placed")
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useWithMainHand(BlockPlacingMethodWrapper method) {
        BlockAutomation.INSTANCE.useItem(new ItemSource.Hand(InteractionHand.MAIN_HAND), method.getMethod());
    }

    @MethodDescription("Uses the off-hand item at current coordinates")
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useWithOffHand() {
        useWithOffHand(BlockPlacingMethodWrapper.ANY);
    }

    @MethodDescription("Uses the off-hand item at current coordinates, method specifies how block is placed")
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void useWithOffHand(BlockPlacingMethodWrapper method) {
        BlockAutomation.INSTANCE.useItem(new ItemSource.Hand(InteractionHand.OFF_HAND), method.getMethod());
    }

    @MethodDescription("""
            Places block state at current coordinates, orientation is derived from the state.
            Example: blockAutomation.placeBlock(BlockState.fromBlock("piston").with("facing", "up"));
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void placeBlock(BlockStateWrapper state) {
        BlockAutomation.INSTANCE.placeBlock(state.getState());
    }

    @MethodDescription("""
            Breaks block with currently equipped item
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void breakBlock() {
        BlockAutomation.INSTANCE.breakBlock(new ItemSource.Hand(InteractionHand.MAIN_HAND));
    }

    @MethodDescription("""
            Breaks block with item id you specify
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void breakBlock(String itemId) {
        Item item = RegistryExtensions.safeParseNoDefault(BuiltInRegistries.ITEM, itemId);
        if (item != null) {
            BlockAutomation.INSTANCE.breakBlock(stack -> stack.is(item));
        }
    }

    @MethodDescription("""
            Breaks block with item id and enchantment id you specify
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void breakBlock(String itemId, String enchantmentId) {
        Item item = RegistryExtensions.safeParseNoDefault(BuiltInRegistries.ITEM, itemId);
        if (item != null) {
            ResourceLocation enchantment = ResourceLocation.tryParse(enchantmentId);
            if (enchantment != null) {
                BlockAutomation.INSTANCE.breakBlock(stack -> {
                    if (!stack.is(item)) {
                        return false;
                    }
                    return EnchantmentHelper.getEnchantments(stack).keySet().stream().anyMatch(e -> enchantment.equals(BuiltInRegistries.ENCHANTMENT.getKey(e)));
                });
            }
        }
    }

    @MethodDescription("""
            Breaks block with an item that matches custom condition
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void breakBlock(ItemStackPredicate predicate) {
        BlockAutomation.INSTANCE.breakBlock(stack -> predicate.test(new ItemStackWrapper(stack)));
    }

    @MethodDescription("""
            Breaks block with tool selected by Auto Tool module.
            Auto Tool module may be disabled, it will still work. Uses current settings of Auto Tool module.
            """)
    @ApiVisibility(ApiType.BLOCK_AUTOMATION)
    public void breakBlockAutoTool() {
        BlockAutomation.INSTANCE.breakBlock(new ItemSource.AutoTool());
    }
}