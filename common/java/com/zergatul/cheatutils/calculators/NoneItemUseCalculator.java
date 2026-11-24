package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.ItemUsePositions;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.blocks.itemuse.RotationRequirement;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import com.zergatul.cheatutils.utils.RotationUtils;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Doesn't aim at hit location, vanilla server doesn't check if clicked face is visible.
 * Sends rotation only when block orientation requires it.
 */
@NullMarked
public class NoneItemUseCalculator extends ItemUseCalculator {

    private final @Nullable RotationLimits limits;

    public NoneItemUseCalculator(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, @Nullable ItemUsePositions positions, InteractionConfig config) {
        super(level, gameMode, player, provider, positions, config);
        this.limits = RotationLimits.from(config);
    }

    @Override
    protected ItemUseAim aim(ItemUseTarget target, Rotation server, Rotation client) {
        if (limits != null) {
            // no rotation to hit location is performed, we only check if it is within limits
            Rotation look = RotationUtils.getRotation(player.getEyePosition(), target.hit().getLocation());
            Rotation delta = new Rotation(look.xRot() - client.xRot(), Mth.wrapDegrees(look.yRot() - client.yRot()));
            if (!limits.contains(delta)) {
                return ItemUseAim.IMPOSSIBLE;
            }
        }

        RotationRequirement requirement = target.rotation();
        if (requirement == null) {
            return new ItemUseAim.OnTarget(null, target.hit());
        }

        // closest returns client rotation when it already satisfies requirement
        return new ItemUseAim.OnTarget(requirement.closest(client), target.hit());
    }
}