package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.FastBreakConfig;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.modules.hacks.FastBreak;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockBehaviourBlockStateBase {

    @Inject(at = @At("RETURN"), method = "getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F", cancellable = true)
    private void onGetDestroyProgress(Player player, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        if (player.level().isClientSide()) {
            FastBreakConfig config = FastBreak.INSTANCE.getSettings().get();
            if (config.enabled()) {
                float oldValue = info.getReturnValue();
                float newValue = (float) (oldValue * config.factor());
                if (oldValue < 1 && newValue >= 1) {
                    // we cannot make block instamineable
                    info.setReturnValue(0.999999f);
                } else {
                    info.setReturnValue(newValue);
                }
            }
        }
    }
}