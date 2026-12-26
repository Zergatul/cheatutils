package com.zergatul.cheatutils.blocks.itemuse;

import com.zergatul.cheatutils.calculators.RangeCalculator;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Finds all ways to perform {@link ItemUseRequest} at position. Doesn't depend on aim mode and doesn't change any state.
 */
@NullMarked
public class ItemUsePlanner {

    private final Level level;
    private final LocalPlayer player;
    private final InteractionConfig config;

    public ItemUsePlanner(Level level, LocalPlayer player, InteractionConfig config) {
        this.level = level;
        this.player = player;
        this.config = config;
    }

    public double getMaxRange() {
        return RangeCalculator.getBlockInteractionRange(player, config);
    }

    /**
     * Max distance from eyes to center of position which can have targets. Range is checked against clicked block,
     * which is a neighbor of the position.
     */
    public double getScanRange() {
        return getMaxRange() + 2;
    }

    /** @return targets ordered by preference, empty when request is not possible at this position */
    public List<ItemUseTarget> plan(BlockPos pos, ItemUseRequest request) {
        if (request instanceof ItemUseRequest.PlaceBlock place) {
            return planPlacement(pos, place);
        }
        if (request instanceof ItemUseRequest.UseOnBlock) {
            return planUseOn(pos);
        }
        if (request instanceof ItemUseRequest.BreakBlock) {
            return planBreak(pos);
        }
        throw new IllegalStateException("Unexpected request: " + request);
    }

    /** Same targets as using item on the block, server checks range the same way */
    private List<ItemUseTarget> planBreak(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof LiquidBlock) {
            return List.of();
        }
        if (state.getDestroySpeed(level, pos) < 0 && !player.isCreative()) {
            // unbreakable, for example bedrock
            return List.of();
        }
        // TODO: blockActionRestricted (adventure mode), creative mode with sword
        return planUseOn(pos);
    }

    private List<ItemUseTarget> planPlacement(BlockPos pos, ItemUseRequest.PlaceBlock request) {
        if (level.isOutsideBuildHeight(pos)) {
            // Level.setBlock fails there, for example clicked on top of a block at max height
            return List.of();
        }

        if (!level.getBlockState(pos).canBeReplaced()) {
            return List.of();
        }

        if (!canPlace(pos, request.state())) {
            return List.of();
        }

        PlacementRequirements requirements = request.requirements();
        List<ItemUseTarget> targets = new ArrayList<>();
        for (Direction face : requirements.faces()) {
            BlockPos supportPos = pos.relative(face.getOpposite());
            BlockState support = level.getBlockState(supportPos);
            if (support.canBeReplaced() || isInteractive(support, supportPos)) {
                continue;
            }

            if (!canClick(supportPos)) {
                continue;
            }

            HitArea area = getSupportArea(pos, support, supportPos, face, requirements.hitHeight());
            if (request.state() != null && replacesSupport(request.state(), supportPos, area)) {
                continue;
            }

            targets.add(new ItemUseTarget(pos, supportPos, area, requirements.rotation()));
        }

        if (targets.isEmpty() && config.attachToAir() && canClick(pos)) {
            // clicking on replaceable block places into it (BlockPlaceContext.replaceClicked),
            // clicked face and hit location affect orientation the same way as with real support
            for (Direction face : requirements.faces()) {
                // side of the position where support would be
                HitArea side = HitArea.of(new AABB(pos), face.getOpposite(), false);
                HitArea area = new HitArea(face, side.box(), false).withHeight(requirements.hitHeight(), pos.getY());
                targets.add(new ItemUseTarget(pos, pos, Objects.requireNonNull(area), requirements.rotation()));
            }
        }

        // TODO: better preference, for example closest to current server rotation
        Vec3 eye = player.getEyePosition();
        targets.sort(Comparator.comparingDouble(t -> t.area().center().distanceToSqr(eye)));
        return targets;
    }

    private List<ItemUseTarget> planUseOn(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !canClick(pos)) {
            return List.of();
        }

        // faces player can see, face pointing towards player goes first
        Vec3 eye = player.getEyePosition();
        Vec3 offset = eye.subtract(Vec3.atCenterOf(pos));
        AABB bounds = getOutlineBounds(state, pos);
        List<ItemUseTarget> targets = new ArrayList<>();
        for (Direction face : Direction.values()) {
            if (getFaceOffset(offset, face) > 0.5) {
                targets.add(new ItemUseTarget(pos, pos, HitArea.of(bounds, face, true), null));
            }
        }
        targets.sort(Comparator.comparingDouble(t -> -getFaceOffset(offset, t.area().face())));
        return targets;
    }

    /**
     * Clicked block can take the item itself, for example bottom slab clicked on top with the same slab becomes double
     * slab, and position stays empty. Uses block's own {@code canBeReplaced(context)}, same as vanilla placement.
     * Checked with hit at the area center, while aim modes may click other point of the area.
     */
    private boolean replacesSupport(BlockState state, BlockPos supportPos, HitArea area) {
        ItemStack stack = new ItemStack(state.getBlock().asItem());
        BlockHitResult hit = new BlockHitResult(area.center(), area.face(), supportPos, false);
        return new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack, hit).replacingClickedOnBlock();
    }

    /** Distance from block center to the point along face normal, more than 0.5 when point is in front of the face */
    private static double getFaceOffset(Vec3 offset, Direction face) {
        return offset.get(face.getAxis()) * face.getAxisDirection().getStep();
    }

    /** Clicked face of the support outline, so aim modes look at the block itself, not at empty part of its cell */
    private HitArea getSupportArea(BlockPos pos, BlockState support, BlockPos supportPos, Direction face, HitHeight height) {
        HitArea area = HitArea.of(getOutlineBounds(support, supportPos), face, true).withHeight(height, pos.getY());
        if (area != null) {
            return area;
        }

        // outline doesn't have required half, for example side of bottom slab with top half required;
        // server accepts any location near clicked block, so use cell face
        return Objects.requireNonNull(HitArea.of(new AABB(supportPos), face, true).withHeight(height, pos.getY()));
    }

    private AABB getOutlineBounds(BlockState state, BlockPos pos) {
        VoxelShape shape = state.getShape(level, pos, CollisionContext.of(player));
        AABB cell = new AABB(pos);
        if (shape.isEmpty()) {
            return cell;
        }
        // part of outline sticking out of the cell doesn't belong to clicked face
        AABB bounds = shape.bounds().move(pos);
        return bounds.intersects(cell) ? bounds.intersect(cell) : cell;
    }

    private boolean canPlace(BlockPos pos, @Nullable BlockState state) {
        if (state == null) {
            // unknown block, assume full cube
            return level.isUnobstructed(Blocks.STONE.defaultBlockState(), pos, CollisionContext.of(player));
        }

        // same checks as BlockItem.canPlace, with state we want instead of state for placement
        return state.canSurvive(level, pos) && level.isUnobstructed(state, pos, CollisionContext.of(player));
    }

    /**
     * Clicking these blocks opens menu or changes their state instead of placing a block, unless player is sneaking.
     * Not complete, only popular blocks.
     */
    private boolean isInteractive(BlockState state, BlockPos pos) {
        if (player.isSecondaryUseActive()) {
            return false;
        }

        Block block = state.getBlock();
        return
                state.getMenuProvider(level, pos) != null ||
                block instanceof DoorBlock ||
                block instanceof TrapDoorBlock ||
                block instanceof FenceGateBlock ||
                block instanceof ButtonBlock ||
                block instanceof LeverBlock ||
                block instanceof DiodeBlock ||
                block instanceof NoteBlock ||
                block instanceof BedBlock ||
                block instanceof BellBlock ||
                block instanceof DaylightDetectorBlock ||
                block instanceof SignBlock;
    }

    /**
     * 1.20.1: server allows 6 blocks from eyes to center of clicked block, vanilla range is always within this limit.
     * Server also checks world border, client doesn't even send item use or start breaking outside it. Server also
     * checks build height, but blocks outside it are void air, and planner never clicks air.
     */
    private boolean canClick(BlockPos clicked) {
        double range = getMaxRange();
        return new AABB(clicked).distanceToSqr(player.getEyePosition()) < range * range &&
                level.getWorldBorder().isWithinBounds(clicked);
    }
}