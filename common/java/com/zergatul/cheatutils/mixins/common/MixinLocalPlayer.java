package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.authlib.GameProfile;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.common.events.ModifyPlayerMovementEvent;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;
import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.configs.modules.StepUpConfig;
import com.zergatul.cheatutils.modules.hacks.ElytraFly;
import com.zergatul.cheatutils.modules.hacks.Movement;
import com.zergatul.cheatutils.modules.hacks.Reach;
import com.zergatul.cheatutils.modules.hacks.StepUp;
import com.zergatul.cheatutils.modules.hacks.fly.FlyHack;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import com.zergatul.mixin.ExecuteAfterIfElseCondition;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayer extends AbstractClientPlayer {

    @Shadow
    @Final
    public ClientPacketListener connection;

    public MixinLocalPlayer(ClientLevel level, GameProfile profile) {
        super(level, profile);
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z"))
    private void onBeforeSendPosition(CallbackInfo info) {
        Events.BeforeSendPlayerPos.trigger();
    }

    // Resolve once, before vanilla compares movement. The packet and the cached
    // last position must use the same coordinates, even when the player is stationary.
    @Inject(
            method = "sendPosition",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D", ordinal = 0))
    private void onPrepareMovement(CallbackInfo info, @Share("movement") LocalRef<ModifyPlayerMovementEvent> shared) {
        var event = new ModifyPlayerMovementEvent(position(), onGround());
        Events.ModifyPlayerMovement.trigger(event);
        shared.set(event);
    }

    @ModifyExpressionValue(
            method = "sendPosition",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"))
    private double onSendPositionModifyX(double original, @Share("movement") LocalRef<ModifyPlayerMovementEvent> shared) {
        return shared.get().position.x;
    }

    @ModifyExpressionValue(
            method = "sendPosition",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"))
    private double onSendPositionModifyY(double original, @Share("movement") LocalRef<ModifyPlayerMovementEvent> shared) {
        return shared.get().position.y;
    }

    @ModifyExpressionValue(
            method = "sendPosition",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"))
    private double onSendPositionModifyZ(double original, @Share("movement") LocalRef<ModifyPlayerMovementEvent> shared) {
        return shared.get().position.z;
    }

    @ModifyExpressionValue(
            method = "sendPosition",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 onSendPositionModifyPosition(Vec3 original, @Share("movement") LocalRef<ModifyPlayerMovementEvent> shared) {
        return shared.get().position;
    }

    @ModifyExpressionValue(
            method = "sendPosition",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z"))
    private boolean onSendPositionModifyOnGround(boolean original, @Share("movement") LocalRef<ModifyPlayerMovementEvent> shared) {
        return shared.get().onGround;
    }

    @ExecuteAfterIfElseCondition(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z"))
    private void onAfterSendPosition() {
        Events.AfterSendPlayerPos.trigger();
    }

    @Inject(at = @At("HEAD"), method = "aiStep()V")
    private void onBeforeAiStep(CallbackInfo info) {
        Events.BeforePlayerAiStep.trigger();
    }

    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/tutorial/Tutorial;onInput(Lnet/minecraft/client/player/ClientInput;)V"))
    private void onModifyPlayerInput(CallbackInfo info) {
        Events.ModifyPlayerInput.trigger();
    }

    @Inject(at = @At("TAIL"), method = "aiStep()V")
    private void onAfterAiStep(CallbackInfo info) {
        Events.AfterPlayerAiStep.trigger();
    }

    @Inject(at = @At("HEAD"), method = "itemUseSpeedMultiplier", cancellable = true)
    private void onBeforeGetItemUseSpeedMultiplier(CallbackInfoReturnable<Float> info) {
        if (Movement.INSTANCE.getSettings().get().disableSlowdownOnUseItem()) {
            info.setReturnValue(1f);
        }
    }

    @ModifyInvocationResult(
            method = "modifyInput",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isMovingSlowly()Z"))
    private static boolean onAiStepCrouchCheck(boolean isMovingSlowly) {
        if (Movement.INSTANCE.getSettings().get().disableCrouchingSlowdown()) {
            return false;
        } else {
            return isMovingSlowly;
        }
    }

    @ModifyConstant(method = "aiStep()V", constant = @Constant(floatValue = 3.0f))
    private float onModifyFlyingHorizontalMultiplier(float value) {
        return ElytraFly.INSTANCE.onModifyFlyingHorizontalMultiplier(value);
    }

    @ModifyExpressionValue(
            method = "tick",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/ClientInput;keyPresses:Lnet/minecraft/world/entity/player/Input;", opcode = Opcodes.GETFIELD))
    private static Input onTickModifyKeyPresses(Input original) {
        if (FlyHack.INSTANCE.getSettings().get().enabled() && original.shift()) {
            return new Input(
                    original.forward(),
                    original.backward(),
                    original.left(),
                    original.right(),
                    original.jump(),
                    false,
                    original.sprint());
        } else {
            return original;
        }
    }

    // Vanilla 26.2 skips interpolation for the local player. Only interpolate visible automated turns.
    @Inject(method = "getViewXRot", at = @At("HEAD"), cancellable = true)
    private void onViewXRot(float partialTick, CallbackInfoReturnable<Float> info) {
        if (FakeRotation.INSTANCE.shouldInterpolateView()) {
            info.setReturnValue(getXRot(partialTick));
        }
    }

    @Inject(method = "getViewYRot", at = @At("HEAD"), cancellable = true)
    private void onViewYRot(float partialTick, CallbackInfoReturnable<Float> info) {
        if (FakeRotation.INSTANCE.shouldInterpolateView()) {
            info.setReturnValue(getYRot(partialTick));
        }
    }

    @Override
    public void lerpMotion(@NonNull Vec3 movement) {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.antiKnockback()) {
            return;
        }
        super.lerpMotion(movement);
    }

    @Override
    public boolean isPushable() {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.antiPush()) {
            // entity collisions check this before pushing, other pushes like riptide launch don't
            return false;
        }
        return super.isPushable();
    }

    @Override
    protected float getJumpPower() {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.scaleJumpHeight()) {
            return (float) (Math.sqrt(config.jumpHeightFactor()) * super.getJumpPower());
        } else {
            return super.getJumpPower();
        }
    }

    @ModifyArgs(
            method = "move",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void onModifyDeltaMove(Args args) {
        MoverType type = args.get(0);
        Vec3 delta = args.get(1);
        if (type == MoverType.SELF) {
            args.set(1, ElytraFly.INSTANCE.onModifyDeltaMove(delta));
        }
    }

    @Inject(at = @At("HEAD"), method = "openTextEdit", cancellable = true)
    private void onOpenTextEdit(SignBlockEntity sign, boolean front, CallbackInfo info) {
        Privacy.INSTANCE.checkSign(sign.getBackText(), sign.getFrontText())
                .ifPresent(reason -> {
                    this.connection.getConnection().disconnect(reason);
                    info.cancel();
                });
    }

    @Override
    public boolean isPushedByFluid() {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.disableWaterPush()) {
            return false;
        } else {
            return super.isPushedByFluid();
        }
    }

    @Override
    public double blockInteractionRange() {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideReachDistance()) {
            return config.reachDistance();
        } else {
            return super.blockInteractionRange();
        }
    }

    @Override
    public double entityInteractionRange() {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideAttackRange()) {
            return config.attackRange();
        } else {
            return super.entityInteractionRange();
        }
    }

    @Override
    public float maxUpStep() {
        StepUpConfig config = StepUp.INSTANCE.getSettings().get();
        if (config.enabled()) {
            return (float) config.height();
        } else {
            return super.maxUpStep();
        }
    }
}