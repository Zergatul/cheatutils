package com.zergatul.cheatutils.blocks.itemuse;

import com.zergatul.cheatutils.blocks.BlockPlacingMethod;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import org.jspecify.annotations.NullMarked;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * Converts what we want to get into how to place it. Supports only popular vanilla blocks, everything else is placed
 * with {@link PlacementRequirements#ANY}. Rules are matched by block class, because the same property
 * (for example {@code facing}) is set from different inputs: pistons use look direction, end rods use clicked face.
 */
@NullMarked
public final class PlacementRules {

    private PlacementRules() {}

    /** For Schematica */
    public static PlacementRequirements forState(BlockState state) {
        Block block = state.getBlock();

        // FACING = opposite of look direction
        if (block instanceof PistonBaseBlock || block instanceof DispenserBlock || block instanceof BarrelBlock) {
            return PlacementRequirements.rotation(new RotationRequirement.Looking(state.getValue(BlockStateProperties.FACING).getOpposite()));
        }

        // FACING = look direction
        if (block instanceof ObserverBlock) {
            return PlacementRequirements.rotation(new RotationRequirement.Looking(state.getValue(BlockStateProperties.FACING)));
        }

        // FACING = clicked face
        if (block instanceof RodBlock || block instanceof ShulkerBoxBlock || block instanceof AmethystClusterBlock) {
            return PlacementRequirements.faces(state.getValue(BlockStateProperties.FACING));
        }

        // FACING = opposite of clicked face, vertical clicks give DOWN
        if (block instanceof HopperBlock) {
            Direction facing = state.getValue(BlockStateProperties.FACING_HOPPER);
            return facing == Direction.DOWN ?
                    PlacementRequirements.faces(Direction.UP, Direction.DOWN) :
                    PlacementRequirements.faces(facing.getOpposite());
        }

        if (block instanceof RotatedPillarBlock) {
            Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
            return PlacementRequirements.faces(
                    Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE),
                    Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
        }

        if (block instanceof SlabBlock) {
            return switch (state.getValue(BlockStateProperties.SLAB_TYPE)) {
                case BOTTOM -> half(false);
                case TOP -> half(true);
                case DOUBLE -> PlacementRequirements.ANY; // TODO: requires 2 placements
            };
        }

        // FACING = horizontal direction
        if (block instanceof StairBlock) {
            boolean top = state.getValue(BlockStateProperties.HALF) == Half.TOP;
            return half(top).withRotation(new RotationRequirement.Horizontal(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }

        // FACING = opposite of horizontal direction
        if (block instanceof AbstractFurnaceBlock || block instanceof ChestBlock) {
            return PlacementRequirements.rotation(new RotationRequirement.Horizontal(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()));
        }

        // TODO: trapdoors, doors, wall torches, ...
        return PlacementRequirements.ANY;
    }

    /** For Block Automation, keeps meaning of existing script API values */
    public static PlacementRequirements forMethod(BlockPlacingMethod method) {
        return switch (method) {
            case BOTTOM_SLAB -> half(false);
            case TOP_SLAB -> half(true);
            case FACING_TOP, FACING_BOTTOM, FACING_EAST, FACING_WEST, FACING_SOUTH, FACING_NORTH ->
                    PlacementRequirements.rotation(new RotationRequirement.Looking(method.getTargetDirection()));
            case FROM_TOP, FROM_BOTTOM, FROM_HORIZONTAL, FROM_EAST, FROM_WEST, FROM_SOUTH, FROM_NORTH ->
                    // allowed directions point from placed block to supporting block
                    PlacementRequirements.faces(Arrays.stream(method.getAllowedDirections()).map(Direction::getOpposite).toArray(Direction[]::new));
            // ITEM_USE is ItemUseRequest.UseOnBlock, not placement
            // TODO: AIR_PLACE
            default -> PlacementRequirements.ANY;
        };
    }

    private static PlacementRequirements half(boolean top) {
        // clicking bottom face of the block above gives top half, side faces depend on hit height
        Set<Direction> faces = EnumSet.copyOf(Direction.Plane.HORIZONTAL.stream().toList());
        faces.add(top ? Direction.DOWN : Direction.UP);
        return new PlacementRequirements(faces, top ? HitHeight.UPPER : HitHeight.LOWER, null);
    }
}