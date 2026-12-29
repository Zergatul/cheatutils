package com.zergatul.cheatutils.scripting.types;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.zergatul.cheatutils.common.RegistryExtensions;
import com.zergatul.cheatutils.scripting.HiddenMethod;
import com.zergatul.scripting.Getter;
import com.zergatul.scripting.MethodDescription;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

@SuppressWarnings("unused")
@CustomType(name = "BlockState")
public class BlockStateWrapper {

    private final BlockState state;

    public BlockStateWrapper(BlockState state) {
        this.state = state;
    }

    @MethodDescription("""
            Default state of the block, for example BlockState.fromBlock("piston").
            Returns air when block id is unknown.
            """)
    public static BlockStateWrapper fromBlock(String blockId) {
        Block block = RegistryExtensions.safeParse(BuiltInRegistries.BLOCK, blockId);
        return new BlockStateWrapper(block != null ? block.defaultBlockState() : Blocks.AIR.defaultBlockState());
    }

    @MethodDescription("""
            Parses block state in the same format as /setblock command, for example "oak_stairs[facing=east,half=top]".
            Returns air when value cannot be parsed.
            """)
    public static BlockStateWrapper parse(String value) {
        try {
            return new BlockStateWrapper(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, value, false).blockState());
        } catch (CommandSyntaxException e) {
            return new BlockStateWrapper(Blocks.AIR.defaultBlockState());
        }
    }

    @MethodDescription("""
            Returns block state with property changed, for example .with("facing", "up").
            Returns the same state when block doesn't have the property, or value is not valid.
            """)
    public BlockStateWrapper with(String property, String value) {
        for (Property<?> p : state.getProperties()) {
            if (p.getName().equals(property)) {
                return new BlockStateWrapper(setValue(state, p, value));
            }
        }
        return this;
    }

    @HiddenMethod
    public BlockState getState() {
        return state;
    }

    private static <T extends Comparable<T>> BlockState setValue(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    @Getter(name = "block")
    public BlockWrapper getBlock() {
        return new BlockWrapper(state.getBlock());
    }

    public boolean canBeReplaced() {
        return state.canBeReplaced();
    }

    public boolean isFluidSource() {
        return state.getFluidState().isSource();
    }

    @MethodDescription("Checks whether this block state has a property with the specified name.")
    public boolean hasTag(String tag) {
        return state.getValues().anyMatch(e -> e.property().getName().equals(tag));
    }

    @MethodDescription("Returns a boolean property, or false if absent or not boolean. pos is ignored.")
    public boolean getBooleanTag(BlockPosWrapper pos, String tag) {
        return state.getValues()
                .map(Property.Value::property)
                .filter(p -> p.getName().equals(tag) && p instanceof BooleanProperty)
                .findFirst()
                .map(p -> (Boolean) state.getValue(p))
                .orElse(false);
    }

    @MethodDescription("Returns an integer property, or Integer.MIN_VALUE if absent or not integer. pos is ignored.")
    public int getIntegerTag(BlockPosWrapper pos, String tag) {
        return state.getValues()
                .map(Property.Value::property)
                .filter(p -> p.getName().equals(tag) && p instanceof IntegerProperty)
                .findFirst()
                .map(p -> (Integer) state.getValue(p))
                .orElse(Integer.MIN_VALUE);
    }

    @MethodDescription("Returns an enum property, or an empty string if absent or not enum. pos is ignored.")
    public String getEnumTag(BlockPosWrapper pos, String tag) {
        return state.getValues()
                .map(Property.Value::property)
                .filter(p -> p.getName().equals(tag) && p instanceof EnumProperty<?>)
                .findFirst()
                .map(p -> state.getValue(p).toString())
                .orElse("");
    }
}