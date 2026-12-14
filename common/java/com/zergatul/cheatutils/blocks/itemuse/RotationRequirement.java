package com.zergatul.cheatutils.blocks.itemuse;

import com.zergatul.cheatutils.utils.MathUtils;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.jspecify.annotations.NullMarked;

/**
 * Rotation server must have when item use packet arrives, so block gets required orientation.
 * Requirements are satisfied only by rotations at least {@link #MARGIN} degrees away from direction boundaries,
 * so float differences between client and server math don't matter.
 */
@NullMarked
public sealed interface RotationRequirement {

    float MARGIN = 2;

    /** {@link #closest} moves this much inside allowed range, so float rounding doesn't put result outside */
    float INSIDE = 0.01f;

    boolean isSatisfied(Rotation rotation);

    /** Rotation close to {@code from} which satisfies requirement; {@code from} itself when it already does */
    Rotation closest(Rotation from);

    /**
     * How many previous ticks rotation must already satisfy requirement before item use.
     * Server updates {@code yHeadRot} from {@code yRot} only in player tick, which runs after packets received
     * before it. Waiting only 1 client tick may fail when packets from 2 client ticks arrive between server ticks.
     */
    int requiredHoldTicks();

    /**
     * Server {@code yRot} must point to this direction ({@code UseOnContext.getHorizontalDirection}).
     * Server updates {@code yRot} immediately when rotation packet arrives.
     * Used by stairs, doors, furnaces, chests.
     */
    record Horizontal(Direction direction) implements RotationRequirement {

        private static final float MAX_DELTA = 45 - MARGIN;

        @Override
        public boolean isSatisfied(Rotation rotation) {
            return Math.abs(Mth.wrapDegrees(rotation.yRot() - direction.toYRot())) <= MAX_DELTA;
        }

        @Override
        public Rotation closest(Rotation from) {
            float delta = Mth.wrapDegrees(from.yRot() - direction.toYRot());
            if (Math.abs(delta) <= MAX_DELTA) {
                return from;
            }
            // move relative to from.yRot, so yaw stays continuous and doesn't jump by 360
            return new Rotation(from.xRot(), from.yRot() + Math.copySign(MAX_DELTA - INSIDE, delta) - delta);
        }

        @Override
        public int requiredHoldTicks() {
            return 0;
        }
    }

    /**
     * Nearest looking direction must be this direction ({@code BlockPlaceContext.getNearestLookingDirection}).
     * Uses {@code xRot} and {@code yHeadRot}. Used by pistons, observers, dispensers, droppers, barrels.
     */
    record Looking(Direction direction) implements RotationRequirement {

        // with xRot beyond 45 degrees vertical component wins for any yaw, so stale yHeadRot doesn't matter
        private static final float MIN_VERTICAL_XROT = 45 + MARGIN;
        private static final float MAX_HORIZONTAL_YAW_DELTA = 45 - MARGIN;

        @Override
        public boolean isSatisfied(Rotation rotation) {
            return switch (direction) {
                case UP -> rotation.xRot() <= -MIN_VERTICAL_XROT;
                case DOWN -> rotation.xRot() >= MIN_VERTICAL_XROT;
                default -> {
                    float delta = Mth.wrapDegrees(rotation.yRot() - direction.toYRot());
                    yield Math.abs(delta) <= MAX_HORIZONTAL_YAW_DELTA && Math.abs(rotation.xRot()) <= getMaxHorizontalXRot(delta);
                }
            };
        }

        @Override
        public Rotation closest(Rotation from) {
            if (isSatisfied(from)) {
                return from;
            }
            return switch (direction) {
                case UP -> from.withXRot(-MIN_VERTICAL_XROT);
                case DOWN -> from.withXRot(MIN_VERTICAL_XROT);
                default -> {
                    float delta = Mth.wrapDegrees(from.yRot() - direction.toYRot());
                    float clamped = MathUtils.clamp(delta, -MAX_HORIZONTAL_YAW_DELTA + INSIDE, MAX_HORIZONTAL_YAW_DELTA - INSIDE);
                    float maxXRot = getMaxHorizontalXRot(clamped) - INSIDE;
                    // move relative to from.yRot, so yaw stays continuous and doesn't jump by 360
                    yield new Rotation(MathUtils.clamp(from.xRot(), -maxXRot, maxXRot), from.yRot() + clamped - delta);
                }
            };
        }

        @Override
        public int requiredHoldTicks() {
            return direction.getAxis().isHorizontal() ? 2 : 0;
        }

        /**
         * Horizontal direction wins when horizontal component along its axis is larger than vertical one:
         * {@code cos(xRot) * cos(yawDelta) > |sin(xRot)|}, so {@code |xRot| < atan(cos(yawDelta))}
         */
        private static float getMaxHorizontalXRot(float yawDelta) {
            return (float) Math.toDegrees(Math.atan(Math.cos(Math.toRadians(yawDelta)))) - MARGIN;
        }
    }
}