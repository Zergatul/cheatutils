package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.modules.hacks.HitboxSize;
import com.zergatul.mixin.InvokeReceiver;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileUtil.class)
public abstract class MixinProjectileUtil {

    @ModifyInvocationResult(
            method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB onModifyEntityBoundingBoxForHitCalculation(AABB original, @InvokeReceiver Entity entity) {
        return HitboxSize.INSTANCE.get(entity, original);
    }
}