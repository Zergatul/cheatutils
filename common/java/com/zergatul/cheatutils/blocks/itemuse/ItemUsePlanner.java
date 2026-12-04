package com.zergatul.cheatutils.blocks.itemuse;

import com.zergatul.cheatutils.calculators.RangeCalculator;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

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
        return switch (request) {
            case ItemUseRequest.PlaceBlock place -> planPlacement(pos, place);
            case ItemUseRequest.UseOnBlock _ -> planUseOn(pos);
        };
    }

    private List<ItemUseTarget> planPlacement(BlockPos pos, ItemUseRequest.PlaceBlock request) {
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

            if (!isInRange(supportPos)) {
                continue;
            }

            Vec3 location = getHitLocation(pos, face, requirements.hitHeight());
            targets.add(new ItemUseTarget(pos, new BlockHitResult(location, face, supportPos, false), requirements.rotation()));
        }

        if (targets.isEmpty() && config.attachToAir() && isInRange(pos)) {
            // clicking on replaceable block places into it (BlockPlaceContext.replaceClicked),
            // clicked face and hit location affect orientation the same way as with real support
            for (Direction face : requirements.faces()) {
                Vec3 location = getHitLocation(pos, face, requirements.hitHeight());
                targets.add(new ItemUseTarget(pos, new BlockHitResult(location, face, pos, false), requirements.rotation()));
            }
        }

        // TODO: better preference, for example closest to current server rotation
        Vec3 eye = player.getEyePosition();
        targets.sort(Comparator.comparingDouble(t -> t.hit().getLocation().distanceToSqr(eye)));
        return targets;
    }

    private List<ItemUseTarget> planUseOn(BlockPos pos) {
        if (level.getBlockState(pos).isAir() || !isInRange(pos)) {
            return List.of();
        }

        // click on the face looking towards player
        Vec3 center = Vec3.atCenterOf(pos);
        Direction face = Direction.getApproximateNearest(player.getEyePosition().subtract(center));
        Vec3 location = center.relative(face, 0.5);
        return List.of(new ItemUseTarget(pos, new BlockHitResult(location, face, pos, false), null));
    }

    private boolean canPlace(BlockPos pos, @Nullable BlockState state) {
        if (state == null) {
            // unknown block, assume full cube
            return level.isUnobstructed(Blocks.STONE.defaultBlockState(), pos, CollisionContext.placementContext(player));
        }

        // same checks as BlockItem.canPlace, with state we want instead of state for placement
        return state.canSurvive(level, pos) && level.isUnobstructed(state, pos, CollisionContext.placementContext(player));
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

    private static Vec3 getHitLocation(BlockPos pos, Direction face, HitHeight height) {
        // point on the boundary between supporting block and pos
        Vec3 center = Vec3.atCenterOf(pos).relative(face.getOpposite(), 0.5);
        if (face.getAxis().isVertical()) {
            return center;
        }
        return switch (height) {
            case ANY -> center;
            case LOWER -> center.add(0, -0.25, 0);
            case UPPER -> center.add(0, 0.25, 0);
        };
    }

    /** Server checks distance from eyes to clicked block, with 1 block buffer we don't use */
    private boolean isInRange(BlockPos clicked) {
        double range = getMaxRange();
        return new AABB(clicked).distanceToSqr(player.getEyePosition()) < range * range;
    }
}