package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.hacks.TridentHack;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(TridentItem.class)
public abstract class MixinTridentItem {

    @ModifyInvocationResult(
            method = "releaseUsing",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private static boolean onReleaseModifyIsInWaterOrRain(boolean original) {
        return TridentHack.INSTANCE.shouldOverrideIsInWater() || original;
    }

    @ModifyArg(
            method = "releaseUsing",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;push(DDD)V"),
            index = 0)
    private double onModifyPlayerPushX(double value) {
        return value * TridentHack.INSTANCE.getPushMultiplier();
    }

    @ModifyArg(
            method = "releaseUsing",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;push(DDD)V"),
            index = 1)
    private double onModifyPlayerPushY(double value) {
        return value * TridentHack.INSTANCE.getPushMultiplier();
    }

    @ModifyArg(
            method = "releaseUsing",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;push(DDD)V"),
            index = 2)
    private double onModifyPlayerPushZ(double value) {
        return value * TridentHack.INSTANCE.getPushMultiplier();
    }

    @ModifyInvocationResult(
            method = "use",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private static boolean onUseModifyIsInWaterOrRain(boolean original) {
        return TridentHack.INSTANCE.shouldOverrideIsInWater() || original;
    }
}