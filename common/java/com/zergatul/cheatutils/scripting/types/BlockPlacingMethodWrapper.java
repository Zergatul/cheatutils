package com.zergatul.cheatutils.scripting.types;

import com.zergatul.cheatutils.blocks.BlockPlacingMethod;
import com.zergatul.cheatutils.scripting.HiddenMethod;
import com.zergatul.scripting.PropertyDescription;
import com.zergatul.scripting.type.CustomType;

/**
 * Script side of {@link BlockPlacingMethod}. Separate class, so enum methods and {@link Enum} base type are not exposed.
 */
@SuppressWarnings("unused")
@CustomType(name = "BlockPlacingMethod")
public class BlockPlacingMethodWrapper {

    @PropertyDescription("Any clicked face and rotation")
    public static final BlockPlacingMethodWrapper ANY = new BlockPlacingMethodWrapper(BlockPlacingMethod.ANY);

    @PropertyDescription("Lower half of slabs, stairs, trapdoors")
    public static final BlockPlacingMethodWrapper BOTTOM_SLAB = new BlockPlacingMethodWrapper(BlockPlacingMethod.BOTTOM_SLAB);

    @PropertyDescription("Upper half of slabs, stairs, trapdoors")
    public static final BlockPlacingMethodWrapper TOP_SLAB = new BlockPlacingMethodWrapper(BlockPlacingMethod.TOP_SLAB);

    @PropertyDescription("Facing up, for blocks like piston")
    public static final BlockPlacingMethodWrapper FACING_TOP = new BlockPlacingMethodWrapper(BlockPlacingMethod.FACING_TOP);

    @PropertyDescription("Facing down, for blocks like piston")
    public static final BlockPlacingMethodWrapper FACING_BOTTOM = new BlockPlacingMethodWrapper(BlockPlacingMethod.FACING_BOTTOM);

    @PropertyDescription("Facing east, for blocks like piston")
    public static final BlockPlacingMethodWrapper FACING_EAST = new BlockPlacingMethodWrapper(BlockPlacingMethod.FACING_EAST);

    @PropertyDescription("Facing west, for blocks like piston")
    public static final BlockPlacingMethodWrapper FACING_WEST = new BlockPlacingMethodWrapper(BlockPlacingMethod.FACING_WEST);

    @PropertyDescription("Facing south, for blocks like piston")
    public static final BlockPlacingMethodWrapper FACING_SOUTH = new BlockPlacingMethodWrapper(BlockPlacingMethod.FACING_SOUTH);

    @PropertyDescription("Facing north, for blocks like piston")
    public static final BlockPlacingMethodWrapper FACING_NORTH = new BlockPlacingMethodWrapper(BlockPlacingMethod.FACING_NORTH);

    @PropertyDescription("Click on top of the block below, for items like seeds")
    public static final BlockPlacingMethodWrapper FROM_TOP = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_TOP);

    @PropertyDescription("Click on bottom of the block above")
    public static final BlockPlacingMethodWrapper FROM_BOTTOM = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_BOTTOM);

    @PropertyDescription("Click on side of horizontal neighbor")
    public static final BlockPlacingMethodWrapper FROM_HORIZONTAL = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_HORIZONTAL);

    @PropertyDescription("Click on west side of the block to the east")
    public static final BlockPlacingMethodWrapper FROM_EAST = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_EAST);

    @PropertyDescription("Click on east side of the block to the west")
    public static final BlockPlacingMethodWrapper FROM_WEST = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_WEST);

    @PropertyDescription("Click on north side of the block to the south")
    public static final BlockPlacingMethodWrapper FROM_SOUTH = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_SOUTH);

    @PropertyDescription("Click on south side of the block to the north")
    public static final BlockPlacingMethodWrapper FROM_NORTH = new BlockPlacingMethodWrapper(BlockPlacingMethod.FROM_NORTH);

    @PropertyDescription("Click on the block itself, for items like bone meal")
    public static final BlockPlacingMethodWrapper ITEM_USE = new BlockPlacingMethodWrapper(BlockPlacingMethod.ITEM_USE);

    private final BlockPlacingMethod method;

    private BlockPlacingMethodWrapper(BlockPlacingMethod method) {
        this.method = method;
    }

    @HiddenMethod
    public BlockPlacingMethod getMethod() {
        return method;
    }
}