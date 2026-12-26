package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.utils.MathUtils;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Finds small rotation delta, so the look ray picks the target entity the same way vanilla does: first hit returned by
 * {@link RayCastCalculator} within range should be the target. Blocks (outline shapes) and other pickable entities in
 * front of the target block line of sight.
 * <p>
 * Search order:
 * <ol>
 *     <li>Current rotation.</li>
 *     <li>Unobstructed minimal rotation within limits from {@link DeltaRotationCalculator}. If there is no such
 *     rotation, the search stops.</li>
 *     <li>Grid of points on target bounding box faces facing the eye, limited by {@link #SAMPLE_BUDGET}. Points are
 *     checked in order of rotation distance, and the first visible point wins.</li>
 * </ol>
 * Sampling is an approximation: visible openings narrower than sample spacing can be missed, and the result is the
 * smallest rotation among samples, not the smallest possible rotation.
 */
@NullMarked
public class LineOfSightRotationCalculator {

    private static final int SAMPLE_BUDGET = 64;
    private static final int MIN_FACE_SAMPLES = 4;

    private final RayCastCalculator rayCasts;

    public LineOfSightRotationCalculator(Level level) {
        this.rayCasts = new RayCastCalculator(level);
    }

    /**
     * @param exclude entity excluded from ray casts, normally the player
     * @param eye ray origin, normally player eyes position
     * @param current current rotation
     * @param target entity to pick
     * @param range max distance to the hit point
     * @param limits max allowed rotation delta per axis, {@code null} for no limit
     * @return rotation delta that should be added to current rotation, {@link Rotation#ZERO} if current rotation
     * already picks the target, {@code null} if no visible rotation was found
     */
    public @Nullable Rotation calculate(Entity exclude, Vec3 eye, Rotation current, Entity target, double range, @Nullable RotationLimits limits) {
        return calculate(exclude, eye, current, current, target, range, limits);
    }

    /**
     * Same as {@link #calculate(Entity, Vec3, Rotation, Entity, double, RotationLimits)}, but limits are relative to
     * {@code center} instead of {@code from}.
     * @param from rotation the delta is measured from
     * @param center rotation the limits are relative to
     * @return rotation delta that should be added to {@code from}, {@link Rotation#ZERO} if {@code from} already picks
     * the target and is within limits, {@code null} if no visible rotation was found
     */
    public @Nullable Rotation calculate(Entity exclude, Vec3 eye, Rotation from, Rotation center, Entity target, double range, @Nullable RotationLimits limits) {
        if (fits(from, center, limits) && picks(exclude, eye, from, target, range)) {
            return Rotation.ZERO;
        }

        AABB box = DeltaRotationCalculator.inset(target.getBoundingBox());
        Rotation delta = DeltaRotationCalculator.calculate(eye, from, box, center, limits);
        if (delta == null) {
            // no rotation within limits hits the box, so no sample can be visible
            return null;
        }
        if (!delta.equals(Rotation.ZERO) && picks(exclude, eye, from.add(delta), target, range)) {
            return delta;
        }

        List<Sample> samples = createSamples(eye, from, center, box, limits);
        samples.sort(Comparator.comparingDouble(Sample::distanceSqr));
        for (Sample sample : samples) {
            if (picks(exclude, eye, from.add(sample.delta()), target, range)) {
                return sample.delta();
            }
        }

        return null;
    }

    /** Checks if the first ray cast hit within range is the target */
    public boolean picks(Entity exclude, Vec3 eye, Rotation rotation, Entity target, double range) {
        Iterator<RayCastCalculator.Entry> iterator = rayCasts.calculate(exclude, eye, rotation, range).iterator();
        return iterator.hasNext() && iterator.next() instanceof RayCastCalculator.EntityEntry entry && entry.getEntity() == target;
    }

    private static boolean fits(Rotation rotation, Rotation center, @Nullable RotationLimits limits) {
        return limits == null || limits.contains(new Rotation(
                rotation.xRot() - center.xRot(),
                Mth.wrapDegrees(rotation.yRot() - center.yRot())));
    }

    private static List<Sample> createSamples(Vec3 eye, Rotation from, Rotation center, AABB box, @Nullable RotationLimits limits) {
        List<Face> faces = new ArrayList<>(3);
        Vec3 sizeX = new Vec3(box.getXsize(), 0, 0);
        Vec3 sizeY = new Vec3(0, box.getYsize(), 0);
        Vec3 sizeZ = new Vec3(0, 0, box.getZsize());
        if (eye.x < box.minX) {
            addFace(faces, eye, new Vec3(box.minX, box.minY, box.minZ), sizeY, sizeZ, box.minX - eye.x);
        } else if (eye.x > box.maxX) {
            addFace(faces, eye, new Vec3(box.maxX, box.minY, box.minZ), sizeY, sizeZ, eye.x - box.maxX);
        }
        if (eye.y < box.minY) {
            addFace(faces, eye, new Vec3(box.minX, box.minY, box.minZ), sizeX, sizeZ, box.minY - eye.y);
        } else if (eye.y > box.maxY) {
            addFace(faces, eye, new Vec3(box.minX, box.maxY, box.minZ), sizeX, sizeZ, eye.y - box.maxY);
        }
        if (eye.z < box.minZ) {
            addFace(faces, eye, new Vec3(box.minX, box.minY, box.minZ), sizeX, sizeY, box.minZ - eye.z);
        } else if (eye.z > box.maxZ) {
            addFace(faces, eye, new Vec3(box.minX, box.minY, box.maxZ), sizeX, sizeY, eye.z - box.maxZ);
        }

        List<Sample> samples = new ArrayList<>(SAMPLE_BUDGET);
        if (faces.isEmpty()) {
            return samples;
        }

        double totalWeight = 0;
        for (Face face : faces) {
            totalWeight += face.weight();
        }

        int distributed = SAMPLE_BUDGET - MIN_FACE_SAMPLES * faces.size();
        for (Face face : faces) {
            double share = totalWeight > 0 ? face.weight() / totalWeight : 1.0 / faces.size();
            int count = MIN_FACE_SAMPLES + (int) (distributed * share);
            addSamples(samples, eye, from, center, face, count, limits);
        }

        return samples;
    }

    private static void addFace(List<Face> faces, Vec3 eye, Vec3 origin, Vec3 u, Vec3 v, double axisDistance) {
        // approximate solid angle: area * cos / distance^2, where cos = axisDistance / distance
        Vec3 center = origin.add(u.scale(0.5)).add(v.scale(0.5));
        double distance = center.distanceTo(eye);
        double area = u.length() * v.length();
        faces.add(new Face(origin, u, v, area * axisDistance / (distance * distance * distance)));
    }

    private static void addSamples(List<Sample> samples, Vec3 eye, Rotation from, Rotation center, Face face, int count, @Nullable RotationLimits limits) {
        double lu = face.u().length();
        double lv = face.v().length();
        int cols, rows;
        if (lu <= 0 && lv <= 0) {
            cols = 1;
            rows = 1;
        } else if (lv <= 0) {
            cols = count;
            rows = 1;
        } else if (lu <= 0) {
            cols = 1;
            rows = count;
        } else {
            cols = MathUtils.clamp((int) Math.round(Math.sqrt(count * lu / lv)), 1, count);
            rows = Math.max(1, count / cols);
        }

        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                Vec3 point = face.origin()
                        .add(face.u().scale((i + 0.5) / cols))
                        .add(face.v().scale((j + 0.5) / rows));
                double dx = point.x - eye.x;
                double dy = point.y - eye.y;
                double dz = point.z - eye.z;
                double xRot = Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                double yRot = Math.toDegrees(Math.atan2(dz, dx)) - 90;
                if (fits(new Rotation((float) xRot, (float) yRot), center, limits)) {
                    Rotation delta = new Rotation(
                            (float) (xRot - from.xRot()),
                            (float) Mth.wrapDegrees(yRot - from.yRot()));
                    samples.add(new Sample(delta, delta.xRot() * delta.xRot() + delta.yRot() * delta.yRot()));
                }
            }
        }
    }

    private record Face(Vec3 origin, Vec3 u, Vec3 v, double weight) {}

    private record Sample(Rotation delta, double distanceSqr) {}
}