package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.NullMarked;

/** What {@link AttackTargetCalculator} does with selected entity */
@NullMarked
public enum EntityAction {

    /** Left click, Kill Aura */
    ATTACK {
        @Override
        public double getMaxReach(LocalPlayer player, InteractionConfig config) {
            AttackRange attackRange = player.getActiveItem().get(DataComponents.ATTACK_RANGE);
            if (attackRange == null) {
                attackRange = AttackRange.defaultFor(player);
            }
            return RangeCalculator.withInteractionConfig(attackRange, config).maxReach();
        }

        @Override
        public void perform(MultiPlayerGameMode gameMode, LocalPlayer player, Entity target) {
            gameMode.attack(player, target);
            player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
            player.connection.send(ServerboundPunchPacket.INSTANCE);
        }
    },

    /** Right click with main hand, Villager Roller opens trades */
    INTERACT {
        @Override
        public double getMaxReach(LocalPlayer player, InteractionConfig config) {
            return RangeCalculator.getEntityInteractionRange(player, config);
        }

        @Override
        public void perform(MultiPlayerGameMode gameMode, LocalPlayer player, Entity target) {
            // hit location is entity position, it matters only for armor stands
            EntityHitResult hit = new EntityHitResult(target);
            if (gameMode.interact(player, target, hit, InteractionHand.MAIN_HAND) instanceof InteractionResult.Success success) {
                if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                    player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
                }
            }
        }
    };

    /** Range with {@link InteractionConfig#rangeMode()} applied */
    public abstract double getMaxReach(LocalPlayer player, InteractionConfig config);

    /** Called after rotation packet was sent */
    public abstract void perform(MultiPlayerGameMode gameMode, LocalPlayer player, Entity target);
}