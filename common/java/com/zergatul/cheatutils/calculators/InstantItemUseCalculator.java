package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.ItemUsePositions;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Looks at the clicked face in the same tick as item use. Rotation also satisfies block orientation requirement,
 * crosshair limits and line of sight; target is impossible when there is no such rotation from current position.
 */
@NullMarked
public class InstantItemUseCalculator extends ItemUseCalculator {

    private final HitAreaAimCalculator aimCalculator;

    public InstantItemUseCalculator(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, @Nullable ItemUsePositions positions, InteractionConfig config) {
        super(level, gameMode, player, provider, positions, config);
        this.aimCalculator = new HitAreaAimCalculator(level, config);
    }

    @Override
    protected ItemUseAim aim(ItemUseTarget target, Rotation server, Rotation client) {
        // smallest change from rotation server already has, it also keeps rotation stable while waiting for hold ticks
        HitAreaAimCalculator.Aim aim = aimCalculator.search(player, player.getEyePosition(), target, server, client);
        return aim != null ? new ItemUseAim.OnTarget(aim.rotation(), aim.hit()) : ItemUseAim.IMPOSSIBLE;
    }
}