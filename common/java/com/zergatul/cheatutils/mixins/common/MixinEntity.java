package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.configs.modules.ElytraTunnelConfig;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import com.zergatul.cheatutils.modules.esp.FreeCam;
import com.zergatul.cheatutils.helpers.MixinEntityHelper;
import com.zergatul.cheatutils.modules.hacks.ElytraTunnel;
import com.zergatul.cheatutils.modules.hacks.Movement;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class MixinEntity {

    @Inject(at = @At("HEAD"), method = "getTeamColor()I", cancellable = true)
    private void onGetTeamColor(CallbackInfoReturnable<Integer> info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        Integer color = EntityEsp.INSTANCE.getOutlineColor((Entity) (Object) this);
        if (color != null) {
            info.setReturnValue(color);
            info.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", cancellable = true)
    private void onGetEyePosition(float partialTickTime, CallbackInfoReturnable<Vec3> info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        FreeCam freeCam = FreeCam.INSTANCE;
        if (freeCam.shouldOverrideCameraEntityPosition((Entity) (Object) this)) {
            info.setReturnValue(new Vec3(freeCam.getX(), freeCam.getY(), freeCam.getZ()));
        }
    }

    @Inject(at = @At("HEAD"), method = "getViewVector(F)Lnet/minecraft/world/phys/Vec3;", cancellable = true)
    private void onGetViewVector(float partialTickTime, CallbackInfoReturnable<Vec3> info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        FreeCam freeCam = FreeCam.INSTANCE;
        if (freeCam.shouldOverrideCameraEntityPosition((Entity) (Object) this)) {
            info.setReturnValue(Entity.calculateViewVector(freeCam.getXRot(), freeCam.getYRot()));
        }
    }

    @Inject(at = @At("TAIL"), method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", cancellable = true)
    private void onCollide(Vec3 vec31, CallbackInfoReturnable<Vec3> info) {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return;
        ElytraTunnelConfig config = ElytraTunnel.INSTANCE.getSettings().get();
        if (config.enabled()) {
            Entity entity = (Entity) (Object) this;
            if (entity instanceof LocalPlayer player) {
                if (player.isFallFlying()) {
                    Vec3 result = info.getReturnValue();
                    AABB aabb = player.getBoundingBox().expandTowards(result);
                    if (aabb.maxY > config.limit()) {
                        info.setReturnValue(new Vec3(result.x, result.y - (aabb.maxY - config.limit()), result.z));
                    }
                }
            }
        }
    }

    @Inject(at = @At("HEAD"), method = "moveRelative(FLnet/minecraft/world/phys/Vec3;)V")
    private void onBeforeMoveRelative(float limit, Vec3 input, CallbackInfo info) {
        var entity = (Entity) (Object) this;
        if (entity instanceof LocalPlayer) {
            MixinEntityHelper.insideMoveRelativeLocalPlayer = true;
        }
    }

    @Inject(at = @At("TAIL"), method = "moveRelative(FLnet/minecraft/world/phys/Vec3;)V")
    private void onAfterMoveRelative(float limit, Vec3 input, CallbackInfo info) {
        var entity = (Entity) (Object) this;
        if (entity instanceof LocalPlayer) {
            MixinEntityHelper.insideMoveRelativeLocalPlayer = false;
        }
    }

    @Inject(at = @At("TAIL"), method = "getInputVector(Lnet/minecraft/world/phys/Vec3;FF)Lnet/minecraft/world/phys/Vec3;", cancellable = true)
    private static void onGetInputVector(Vec3 vec3, float f, float f1, CallbackInfoReturnable<Vec3> info) {
        if (!PanicModeState.isActive(PanicModeCategory.MOVEMENT) && MixinEntityHelper.insideMoveRelativeLocalPlayer) {
            MovementHackConfig config = Movement.INSTANCE.getSettings().get();
            if (config.scaleInputVector()) {
                Vec3 vec = info.getReturnValue();
                info.setReturnValue(new Vec3(vec.x * config.inputVectorFactor(), vec.y, vec.z * config.inputVectorFactor()));
            }
        }
    }
}