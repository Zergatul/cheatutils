package com.zergatul.cheatutils.modules.esp.phantom;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.NullMarked;

/** Generated chest or barrel. Its content depends only on the loot table and its seed. */
@NullMarked
public record PhantomContainer(BlockPos pos, BlockEntityType<?> type, ResourceKey<LootTable> lootTable, long lootTableSeed) {

    /** Chest, trapped chest and barrel have the same size. */
    public static final int SIZE = 27;
}