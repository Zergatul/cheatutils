package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.blocks.itemuse.ItemUsePositions;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseTarget;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.utils.Rotation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Item use counterpart of {@link ManualAttackTargetCalculator}. Player rotates as usual, item is used when player looks
 * at the target: crosshair ray crosses its hit area, and player rotation gives required block orientation.
 */
@NullMarked
public class ManualItemUseCalculator extends ItemUseCalculator {

    private final HitAreaAimCalculator aimCalculator;

    public ManualItemUseCalculator(Level level, MultiPlayerGameMode gameMode, LocalPlayer player, ItemUseRequestProvider provider, @Nullable ItemUsePositions positions, InteractionConfig config) {
        super(level, gameMode, player, provider, positions, config);
        this.aimCalculator = new HitAreaAimCalculator(level, config);
    }

    @Override
    protected ItemUseAim aim(ItemUseTarget target, Rotation server, Rotation client) {
        BlockHitResult hit = aimCalculator.check(player, player.getEyePosition(), target, client, client);
        // claim client rotation even without rotation requirement: hit location relies on it,
        // so another module shouldn't send different rotation in this tick
        return hit != null ? new ItemUseAim.OnTarget(client, hit) : ItemUseAim.IMPOSSIBLE;
    }

    @Override
    protected int getRequiredTicks(ItemUseTarget target) {
        // both count the same previous ticks on target
        return Math.max(super.getRequiredTicks(target), config.requiredTicksOnTarget());
    }
}