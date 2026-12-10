package com.zergatul.cheatutils.mixins.common;

import com.mojang.authlib.GameProfile;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;
import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.configs.modules.StepUpConfig;
import com.zergatul.cheatutils.modules.hacks.ElytraFly;
import com.zergatul.cheatutils.modules.hacks.Reach;
import com.zergatul.cheatutils.modules.hacks.StepUp;
import com.zergatul.cheatutils.modules.scripting.Debugging;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import com.zergatul.mixin.ExecuteAfterIfElseCondition;
import com.zergatul.mixin.ModifyMethodReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.Optional;

@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayer extends AbstractClientPlayer {

    @Shadow
    @Final
    public ClientPacketListener connection;

    public MixinLocalPlayer(ClientLevel level, GameProfile profile) {
        super(level, profile);
    }

    @Inject(
            method = "sendChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z"))
    private void onBeforeSendPosition(CallbackInfo info) {
        Events.BeforeSendPlayerPos.trigger();
    }

    @ExecuteAfterIfElseCondition(
            method = "sendChanges",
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
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return;
        if (com.zergatul.cheatutils.modules.hacks.Movement.INSTANCE.getSettings().get().disableSlowdownOnUseItem()) {
            info.setReturnValue(1f);
        }
    }

    @ModifyMethodReturnValue(
            method = "modifyInput",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isMovingSlowly()Z"))
    private static boolean onAiStepCrouchCheck(boolean isMovingSlowly) {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return isMovingSlowly;
        if (com.zergatul.cheatutils.modules.hacks.Movement.INSTANCE.getSettings().get().disableCrouchingSlowdown()) {
            return false;
        } else {
            return isMovingSlowly;
        }
    }

    @ModifyConstant(method = "aiStep()V", constant = @Constant(floatValue = 3.0f))
    private float onModifyFlyingHorizontalMultiplier(float value) {
        return PanicModeState.isActive(PanicModeCategory.MOVEMENT) ? value : ElytraFly.INSTANCE.onModifyFlyingHorizontalMultiplier(value);
    }

    @Override
    public void lerpMotion(@NonNull Vec3 movement) {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) { super.lerpMotion(movement); return; }
        MovementHackConfig config = com.zergatul.cheatutils.modules.hacks.Movement.INSTANCE.getSettings().get();
        if (config.antiKnockback()) {
            return;
        }
        super.lerpMotion(movement);
    }

    @Override
    public void push(double dx, double dy, double dz) {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) { super.push(dx, dy, dz); return; }
        MovementHackConfig config = com.zergatul.cheatutils.modules.hacks.Movement.INSTANCE.getSettings().get();
        if (config.antiPush()) {
            return;
        }
        super.push(dx, dy, dz);
    }

    @Override
    protected float getJumpPower() {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return super.getJumpPower();
        MovementHackConfig config = com.zergatul.cheatutils.modules.hacks.Movement.INSTANCE.getSettings().get();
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
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return;
        MoverType type = args.get(0);
        Vec3 delta = args.get(1);
        if (type == MoverType.SELF) {
            args.set(1, ElytraFly.INSTANCE.onModifyDeltaMove(delta));
        }
    }

    @Inject(at = @At("HEAD"), method = "openTextEdit", cancellable = true)
    private void onOpenTextEdit(SignBlockEntity sign, SignTextSlot slot, CallbackInfo info) {
        PrivacyConfig config = Privacy.INSTANCE.getSettings().get();
        Privacy privacy = Privacy.INSTANCE;

        if (config.logTranslationExploitDetails()) {
            privacy.forEachExploitable(
                    sign,
                    translatable -> Debugging.INSTANCE.addMessage("Translatable exploit attempt. Key=" + translatable.getKey()),
                    keybind -> Debugging.INSTANCE.addMessage("Keybind exploit attempt. Key=" + keybind.getName()));
        }

        if (!privacy.shouldDisconnectOnTranslationExploit(config)) {
            return;
        }

        Optional.<Component>empty()
                .or(() -> privacy.checkExploitable(sign.getText(SignTextSlot.BACK)))
                .or(() -> privacy.checkExploitable(sign.getText(SignTextSlot.FRONT)))
                .ifPresent(reason -> {
                    this.connection.getConnection().disconnect(reason);
                    info.cancel();
                });
    }

    @Override
    public boolean isPushedByFluid() {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return super.isPushedByFluid();
        MovementHackConfig config = com.zergatul.cheatutils.modules.hacks.Movement.INSTANCE.getSettings().get();
        if (config.disableWaterPush()) {
            return false;
        } else {
            return super.isPushedByFluid();
        }
    }

    @Override
    public double blockInteractionRange() {
        if (PanicModeState.isActive(PanicModeCategory.COMBAT)) return super.blockInteractionRange();
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideReachDistance()) {
            return config.reachDistance();
        } else {
            return super.blockInteractionRange();
        }
    }

    @Override
    public double entityInteractionRange() {
        if (PanicModeState.isActive(PanicModeCategory.COMBAT)) return super.entityInteractionRange();
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (config.overrideAttackRange()) {
            return config.attackRange();
        } else {
            return super.entityInteractionRange();
        }
    }

    @Override
    public float maxUpStep() {
        if (PanicModeState.isActive(PanicModeCategory.MOVEMENT)) return super.maxUpStep();
        StepUpConfig config = StepUp.INSTANCE.getSettings().get();
        if (config.enabled()) {
            return (float) config.height();
        } else {
            return super.maxUpStep();
        }
    }
}