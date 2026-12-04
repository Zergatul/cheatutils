package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.HitArea;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import com.zergatul.cheatutils.utils.RotationUtils;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Finds rotation which looks at {@link HitArea} of item use target and at the same time satisfies its
 * {@link RotationRequirement}, crosshair limits and line of sight. Shared by aim modes which look at hit location.
 * <p>
 * Search order:
 * <ol>
 *     <li>{@code from} rotation, so aim doesn't move while it is still on target.</li>
 *     <li>Grid of points on the area. Point rotation which doesn't satisfy requirement is replaced by
 *     {@link RotationRequirement#closest}, its ray can still cross the area at another point. Candidates are checked
 *     in order of rotation distance from {@code from}, the first one on target wins. Ray casts for line of sight run
 *     only for candidates which passed cheap checks.</li>
 * </ol>
 * Sampling is an approximation: small parts of the area which satisfy everything can be missed.
 */
@NullMarked
public class HitAreaAimCalculator {

    private static final int SAMPLES_PER_AXIS = 5;

    private final RayCastCalculator rayCasts;
    private final @Nullable RotationLimits limits;
    private final boolean lineOfSight;

    public HitAreaAimCalculator(Level level, InteractionConfig config) {
        this(level, RotationLimits.from(config), config.requiresLineOfSight());
    }

    /**
     * @param limits max rotation delta from client rotation per axis, {@code null} for no limit
     * @param lineOfSight first block outline or entity on the ray must be clicked face; not checked for air placement
     */
    public HitAreaAimCalculator(Level level, @Nullable RotationLimits limits, boolean lineOfSight) {
        this.rayCasts = new RayCastCalculator(level);
        this.limits = limits;
        this.lineOfSight = lineOfSight;
    }

    /**
     * Checks if server receiving this rotation together with returned hit gets what target requires
     * @param exclude entity excluded from ray casts, normally the player
     * @param eye ray origin, normally player eyes position
     * @param rotation rotation server receives
     * @param client limits are relative to it
     * @return hit to send, {@code null} if rotation is not on target
     */
    public @Nullable BlockHitResult check(Entity exclude, Vec3 eye, ItemUseTarget target, Rotation rotation, Rotation client) {
        if (!fits(rotation, client)) {
            return null;
        }

        RotationRequirement requirement = target.rotation();
        if (requirement != null && !requirement.isSatisfied(rotation)) {
            return null;
        }

        HitArea area = target.area();
        Vec3 direction = Entity.calculateViewVector(rotation.xRot(), rotation.yRot());
        Vec3 location = area.clip(eye, direction);
        if (location == null) {
            return null;
        }

        if (lineOfSight && area.solid()) {
            // range only needs to reach clicked face, anything farther doesn't matter
            double range = eye.distanceTo(location) + 1;
            Iterator<RayCastCalculator.Entry> iterator = rayCasts.calculate(exclude, eye, direction, range).iterator();
            if (!iterator.hasNext() || !(iterator.next() instanceof RayCastCalculator.BlockEntry entry)) {
                return null;
            }
            if (!entry.getBlockPos().equals(target.clicked()) || entry.getDirection() != area.face() || !area.contains(entry.getLocation())) {
                return null;
            }
            // outline can be different from its bounds, for example stairs, so send point ray actually hits
            location = entry.getLocation();
        }

        return new BlockHitResult(location, area.face(), target.clicked(), false);
    }

    /**
     * @param from rotation to keep or to change as little as possible, normally rotation server received last
     * @param client limits are relative to it
     * @return {@code null} if no rotation was found
     */
    public @Nullable Aim search(Entity exclude, Vec3 eye, ItemUseTarget target, Rotation from, Rotation client) {
        BlockHitResult hit = check(exclude, eye, target, from, client);
        if (hit != null) {
            return new Aim(from, hit);
        }

        RotationRequirement requirement = target.rotation();
        List<Candidate> candidates = new ArrayList<>(SAMPLES_PER_AXIS * SAMPLES_PER_AXIS);
        for (Vec3 point : target.area().samples(SAMPLES_PER_AXIS)) {
            Rotation rotation = RotationUtils.getRotation(eye, point);
            // keep yaw continuous with from, so it doesn't jump by 360
            rotation = new Rotation(rotation.xRot(), from.yRot() + Mth.wrapDegrees(rotation.yRot() - from.yRot()));
            if (requirement != null && !requirement.isSatisfied(rotation)) {
                rotation = requirement.closest(rotation);
            }
            if (fits(rotation, client)) {
                candidates.add(new Candidate(rotation, distanceSqr(from, rotation)));
            }
        }

        candidates.sort(Comparator.comparingDouble(Candidate::distanceSqr));
        for (Candidate candidate : candidates) {
            hit = check(exclude, eye, target, candidate.rotation(), client);
            if (hit != null) {
                return new Aim(candidate.rotation(), hit);
            }
        }

        return null;
    }

    private boolean fits(Rotation rotation, Rotation client) {
        return limits == null || limits.contains(new Rotation(
                rotation.xRot() - client.xRot(),
                Mth.wrapDegrees(rotation.yRot() - client.yRot())));
    }

    private static double distanceSqr(Rotation from, Rotation to) {
        double dx = to.xRot() - from.xRot();
        double dy = Mth.wrapDegrees(to.yRot() - from.yRot());
        return dx * dx + dy * dy;
    }

    /**
     * @param rotation rotation to send
     * @param hit hit to send together with rotation
     */
    public record Aim(Rotation rotation, BlockHitResult hit) {}

    private record Candidate(Rotation rotation, double distanceSqr) {}
}