package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import com.zergatul.cheatutils.utils.RotationUtils;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NullMarked;

/**
 * Looks at hit location in the same tick as item use.
 */
@NullMarked
public class InstantItemUseCalculator extends ItemUseCalculator {

    public InstantItemUseCalculator(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, InteractionConfig config) {
        super(level, gameMode, player, provider, config);
    }

    @Override
    protected ItemUseAim aim(ItemUseTarget target, Rotation server, Rotation client) {
        // TODO: limitAngleFromCrosshair, requiresLineOfSight
        Rotation look = RotationUtils.getRotation(player.getEyePosition(), target.hit().getLocation());
        RotationRequirement requirement = target.rotation();
        if (requirement != null && !requirement.isSatisfied(look)) {
            // TODO: search for hit point on allowed part of the face which also satisfies requirement,
            //  return IMPOSSIBLE when there is none. For now rotation requirement wins over aiming, like NONE
            return new ItemUseAim.OnTarget(requirement.closest(look));
        }
        return new ItemUseAim.OnTarget(look);
    }
}