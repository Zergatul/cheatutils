package com.zergatul.cheatutils.tests.utility;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Map;

/** Tool items check block tags, which are part of the datapack. Unit tests don't load it. */
public final class ToolTags {

    private ToolTags() {}

    @SuppressWarnings("deprecation")
    public static void bind() {
        BuiltInRegistries.BLOCK.bindTags(Map.of(
                BlockTags.MINEABLE_WITH_PICKAXE, List.of(Blocks.STONE.builtInRegistryHolder(), Blocks.DIAMOND_ORE.builtInRegistryHolder()),
                BlockTags.MINEABLE_WITH_SHOVEL, List.of(Blocks.DIRT.builtInRegistryHolder()),
                BlockTags.NEEDS_IRON_TOOL, List.of(Blocks.DIAMOND_ORE.builtInRegistryHolder())));
    }

    /** Built-in registries are shared by all tests. */
    public static void reset() {
        BuiltInRegistries.BLOCK.resetTags();
    }
}