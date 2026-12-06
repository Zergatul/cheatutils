package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.NullMarked;

import java.util.function.Predicate;

/**
 * Which item to use
 */
@NullMarked
public sealed interface ItemSource {

    /** Use whatever is in the hand, Block Automation {@code useItem(hand, method)} */
    record Hand(InteractionHand hand) implements ItemSource {}

    /** Find item on hotbar, or move it from inventory into one of {@code inventoryTransferSlots} */
    record Matching(Predicate<ItemStack> predicate) implements ItemSource {}

    /** Best tool for the target block, selected with current Auto Tool settings, even if Auto Tool is disabled */
    record AutoTool() implements ItemSource {}

    static ItemSource block(Block block) {
        return new Matching(stack -> stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() == block);
    }
}