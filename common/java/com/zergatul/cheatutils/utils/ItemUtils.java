package com.zergatul.cheatutils.utils;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.List;

public class ItemUtils {

    public static boolean isShulkerBox(ItemStack itemStack) {
        if (itemStack.getItem() instanceof BlockItem) {
            Block block = (((BlockItem)itemStack.getItem())).getBlock();
            if (block instanceof ShulkerBoxBlock) {
                return true;
            }
        }

        return false;
    }

    public static NonNullList<ItemStack> getShulkerContent(ItemStack itemStack) {
        CompoundTag compound = BlockItem.getBlockEntityData(itemStack);
        if (compound != null && compound.contains("Items", Tag.TAG_LIST)) {
            NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(compound, list);
            return list;
        }
        return NonNullList.withSize(0, ItemStack.EMPTY);
    }

    // same as private BundleItem.getContents
    public static List<ItemStack> getBundleContent(ItemStack itemStack) {
        CompoundTag compound = itemStack.getTag();
        if (compound == null) {
            return List.of();
        }
        return compound.getList("Items", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).map(ItemStack::of).toList();
    }

    public static int getStackSize(Item item) {
        ItemStack itemStack = new ItemStack(item, 1);
        return itemStack.getMaxStackSize();
    }
}