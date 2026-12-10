package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.PigHackConfig;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.modules.hacks.PigHack;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pig.class)
public abstract class MixinPig {

    @Inject(at = @At("HEAD"), method = "getRiddenSpeed(Lnet/minecraft/world/entity/player/Player;)F", cancellable = true)
    private void onGetRiddenSpeed(Player controller, CallbackInfoReturnable<Float> info) {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return;
        PigHackConfig config = PigHack.INSTANCE.getSettings().get();
        if (config.enabled() && config.overrideSteeringSpeed()) {
            var pig = (Pig) (Object) this;
            if (pig.level().isClientSide()) {
                info.setReturnValue(config.steeringSpeed());
                info.cancel();
            }
        }
    }
}