package com.zergatul.cheatutils.blocks.itemuse;

import net.minecraft.core.Direction;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;

/**
 * How block must be placed to get required orientation
 * @param faces allowed clicked faces of the supporting block; face points from supporting block to placed block
 * @param hitHeight applied to side faces
 * @param rotation {@code null} when rotation doesn't matter
 */
@NullMarked
public record PlacementRequirements(Set<Direction> faces, HitHeight hitHeight, @Nullable RotationRequirement rotation) {

    public static final PlacementRequirements ANY = new PlacementRequirements(EnumSet.allOf(Direction.class), HitHeight.ANY, null);

    public PlacementRequirements {
        faces = Set.copyOf(faces);
    }

    public static PlacementRequirements faces(Direction... faces) {
        return new PlacementRequirements(Set.of(faces), HitHeight.ANY, null);
    }

    public static PlacementRequirements rotation(RotationRequirement rotation) {
        return new PlacementRequirements(ANY.faces, HitHeight.ANY, rotation);
    }

    public PlacementRequirements withRotation(@Nullable RotationRequirement rotation) {
        return new PlacementRequirements(faces, hitHeight, rotation);
    }
}