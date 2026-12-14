package com.zergatul.cheatutils.blocks.itemuse;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.modules.automation.AutoTool;
import com.zergatul.cheatutils.utils.InventorySlot;
import com.zergatul.cheatutils.utils.InventoryUtils;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.function.Predicate;

/**
 * Replacement for {@link com.zergatul.cheatutils.utils.SlotSelector} which works with {@link ItemSource}
 * and {@code InteractionConfig.inventoryTransferSlots}
 */
@NullMarked
public class ItemSelector {

    private final long[] lastSlotUsage = new long[9];

    public ItemSelector() {
        Arrays.fill(lastSlotUsage, Long.MIN_VALUE);
    }

    /**
     * Planning check, doesn't change anything
     * @param allowOffhand {@code true} for item use; breaking and attacking work only with main hand
     */
    public boolean isAvailable(Player player, ItemSource source, ImmutableList<Integer> transferSlots, boolean allowOffhand) {
        return switch (source) {
            case ItemSource.Hand hand -> true;
            case ItemSource.AutoTool autoTool -> true;
            case ItemSource.Matching matching -> {
                Inventory inventory = player.getInventory();
                yield findSlot(inventory, matching.predicate(), 0, 9) >= 0 ||
                        (allowOffhand && matching.predicate().test(player.getOffhandItem())) ||
                        (!transferSlots.isEmpty() && findSlot(inventory, matching.predicate(), 9, 36) >= 0);
            }
        };
    }

    /**
     * Called right before item use. May change selected slot and move items from inventory.
     * @param target block item is used on, Auto Tool selects tool for it
     * @param allowOffhand {@code true} for item use; breaking and attacking work only with main hand
     * @return hand to use, {@code null} when item is not available
     */
    public @Nullable InteractionHand prepare(LocalPlayer player, ItemSource source, ImmutableList<Integer> transferSlots, BlockPos target, boolean allowOffhand) {
        return switch (source) {
            case ItemSource.Hand hand -> hand.hand();
            case ItemSource.AutoTool autoTool -> {
                // TODO: Auto Tool uses its own inventory slot setting, not transferSlots
                AutoTool.INSTANCE.selectToolFor(target);
                yield InteractionHand.MAIN_HAND;
            }
            case ItemSource.Matching matching -> {
                // same order as vanilla right click: main hand first, then offhand
                if (allowOffhand &&
                        !matching.predicate().test(player.getMainHandItem()) &&
                        matching.predicate().test(player.getOffhandItem())) {
                    yield InteractionHand.OFF_HAND;
                }

                int slot = selectSlot(player.getInventory(), matching.predicate(), transferSlots);
                if (slot < 0) {
                    yield null;
                }
                player.getInventory().setSelectedSlot(slot);
                yield InteractionHand.MAIN_HAND;
            }
        };
    }

    private int selectSlot(Inventory inventory, Predicate<ItemStack> predicate, ImmutableList<Integer> transferSlots) {
        if (predicate.test(inventory.getSelectedItem())) {
            return markUsed(inventory.getSelectedSlot());
        }

        int slot = findSlot(inventory, predicate, 0, 9);
        if (slot >= 0) {
            return markUsed(slot);
        }

        if (transferSlots.isEmpty()) {
            return -1;
        }

        slot = findSlot(inventory, predicate, 9, 36);
        if (slot < 0) {
            return -1;
        }

        int destination = transferSlots.get(0) - 1;
        for (int transferSlot : transferSlots) {
            if (lastSlotUsage[transferSlot - 1] < lastSlotUsage[destination]) {
                destination = transferSlot - 1;
            }
        }

        InventoryUtils.moveItemStack(new InventorySlot(slot), new InventorySlot(destination));
        return markUsed(destination);
    }

    private int markUsed(int slot) {
        lastSlotUsage[slot] = System.nanoTime();
        return slot;
    }

    private static int findSlot(Inventory inventory, Predicate<ItemStack> predicate, int from, int to) {
        for (int i = from; i < to; i++) {
            if (predicate.test(inventory.getItem(i))) {
                return i;
            }
        }
        return -1;
    }
}