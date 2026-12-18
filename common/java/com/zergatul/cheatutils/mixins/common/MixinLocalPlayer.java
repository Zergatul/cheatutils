package com.zergatul.cheatutils.mixins.common;

import com.mojang.authlib.GameProfile;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;
import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.configs.modules.StepUpConfig;
import com.zergatul.cheatutils.modules.hacks.ElytraFly;
import com.zergatul.cheatutils.modules.hacks.Movement;
import com.zergatul.cheatutils.modules.hacks.Reach;
import com.zergatul.cheatutils.modules.hacks.StepUp;
import com.zergatul.cheatutils.modules.scripting.Debugging;
import com.zergatul.cheatutils.modules.utilities.Privacy;
import com.zergatul.mixin.ExecuteAfterIfElseCondition;
import com.zergatul.mixin.InvokeReceiver;
import com.zergatul.mixin.MethodArgument;
import com.zergatul.mixin.ModifyInvocationResult;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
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

    @Inject(at = @At("HEAD"), method = "sendPosition()V")
    private void onBeforeSendPosition(CallbackInfo info) {
        Events.BeforeSendPlayerPos.trigger();
    }

    @ExecuteAfterIfElseCondition(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z"))
    private void onAfterSendPosition() {
        Events.AfterSendPlayerPos.trigger();
    }

    @Inject(at = @At("HEAD"), method = "aiStep()V")
    private void onBeforeAiStep(CallbackInfo info) {
        Events.BeforePlayerAiStep.trigger();
    }

    @Inject(at = @At("TAIL"), method = "aiStep()V")
    private void onAfterAiStep(CallbackInfo info) {
        Events.AfterPlayerAiStep.trigger();
    }

    // 1.21.1: no itemUseSpeedMultiplier, aiStep multiplies the input impulses by 0.2 while using an item
    @ModifyConstant(method = "aiStep()V", constant = @Constant(floatValue = 0.2f))
    private float onModifyItemUseSpeedMultiplier(float value) {
        if (Movement.INSTANCE.getSettings().get().disableSlowdownOnUseItem()) {
            return 1f;
        }
        return value;
    }

    @ModifyArg(
            method = "aiStep()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;tick(ZF)V"),
            index = 0)
    private boolean onAiStepInputTick(boolean isMovingSlowly) {
        if (Movement.INSTANCE.getSettings().get().disableCrouchingSlowdown()) {
            return false;
        }
        return isMovingSlowly;
    }

    @ModifyConstant(method = "aiStep()V", constant = @Constant(floatValue = 3.0f))
    private float onModifyFlyingHorizontalMultiplier(float value) {
        return ElytraFly.INSTANCE.onModifyFlyingHorizontalMultiplier(value);
    }

    @Override
    public void lerpMotion(double dx, double dy, double dz) {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.antiKnockback()) {
            return;
        }
        super.lerpMotion(dx, dy, dz);
    }

    @Override
    public void push(double dx, double dy, double dz) {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.antiPush()) {
            return;
        }
        super.push(dx, dy, dz);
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
    private void onOpenTextEdit(SignBlockEntity sign, boolean isFrontText, CallbackInfo info) {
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
                .or(() -> privacy.checkExploitable(sign.getBackText()))
                .or(() -> privacy.checkExploitable(sign.getFrontText()))
                .ifPresent(reason -> {
                    this.connection.getConnection().disconnect(reason);
                    info.cancel();
                });
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean updateFluidHeightAndDoFluidPushing(TagKey<Fluid> fluid, double p_204033_) {
        MovementHackConfig config = Movement.INSTANCE.getSettings().get();
        if (config.disableWaterPush()) {
            Vec3 delta = this.getDeltaMovement();
            boolean result = super.updateFluidHeightAndDoFluidPushing(fluid, p_204033_);
            this.setDeltaMovement(delta);
            return result;
        } else {
            return super.updateFluidHeightAndDoFluidPushing(fluid, p_204033_);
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

    // Since 26.3 vanilla interpolates local player view rotation with partial ticks. Before that view rotation is
    // current rotation, so rotation changed in tick (continuous visible aim) jumps every tick. Vanilla keeps old and
    // current rotation equal between ticks (mouse turns change both by the same delta), so this changes nothing unless
    // rotation was set during the tick. Passenger branch of getViewYRot already interpolates.
    @ModifyInvocationResult(method = "getViewXRot", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getXRot()F"))
    private static float onGetViewXRot(float original, @InvokeReceiver LocalPlayer player, @MethodArgument float partialTicks) {
        return partialTicks == 1 ? original : Mth.lerp(partialTicks, player.xRotO, original);
    }

    @ModifyInvocationResult(method = "getViewYRot", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F"))
    private static float onGetViewYRot(float original, @InvokeReceiver LocalPlayer player, @MethodArgument float partialTicks) {
        return partialTicks == 1 ? original : Mth.rotLerp(partialTicks, player.yRotO, original);
    }
}