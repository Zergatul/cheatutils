package com.zergatul.cheatutils.mixins.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.configs.modules.UserNameConfig;
import com.zergatul.cheatutils.controllers.BlockBreaking;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import com.zergatul.cheatutils.modules.PanicMode;
import com.zergatul.cheatutils.modules.hacks.AirPlace;
import com.zergatul.cheatutils.modules.hacks.InvMove;
import com.zergatul.cheatutils.modules.utilities.UserName;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    public LocalPlayer player;

    @Shadow
    public ClientLevel level;

    @Shadow
    public abstract boolean isGameLoadFinished();

    //Start Attack method, event triggers ==================================
    @Inject(at = @At("HEAD"), method = "startAttack")
    private void onBeforeStartAttack(CallbackInfoReturnable<Boolean> cir) {
        Events.BeforeStartAttack.trigger();
    }

    @Inject(at = @At("RETURN"), method = "startAttack")
    private void onAfterStartAttack(CallbackInfoReturnable<Boolean> cir) {
        Events.AfterStartAttack.trigger();
    }
    //========================================================================

    @Inject(at = @At("HEAD"), method = "shouldEntityAppearGlowing(Lnet/minecraft/world/entity/Entity;)Z", cancellable = true)
    public void onShouldEntityAppearGlowing(Entity entity, CallbackInfoReturnable<Boolean> info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        if (EntityEsp.INSTANCE.shouldEntityHaveOutline(entity)) {
            info.setReturnValue(true);
            info.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "close()V")
    private void onClose(CallbackInfo info) {
        Events.Close.trigger();
    }

    @Inject(at = @At("HEAD"), method = "handleKeybinds()V")
    private void onBeforeHandleKeyBindings(CallbackInfo info) {
        PanicMode.INSTANCE.handleKeyBinding();
        Events.BeforeHandleKeyBindings.trigger();
    }

    @Inject(at = @At("TAIL"), method = "handleKeybinds()V")
    private void onAfterHandleKeyBindings(CallbackInfo info) {
        Events.AfterHandleKeyBindings.trigger();
    }

    @Inject(at = @At("RETURN"), method = "createTitle()Ljava/lang/String;", cancellable = true)
    private void onCreateTitle(CallbackInfoReturnable<String> info) {
        if (PanicModeState.isActive(PanicModeCategory.INTERFACE)) return;
        UserNameConfig config = UserName.INSTANCE.getSettings().get();
        if (config.showNameInTitle()) {
            info.setReturnValue(Minecraft.getInstance().getUser().getName() + " - " + info.getReturnValue());
        }
    }

    @Inject(at = @At("HEAD"), method = "tick()V")
    private void onBeforeTick(CallbackInfo info) {
        if (this.isGameLoadFinished()) {
            Events.ClientTickStart.trigger();
        }
    }

    @Inject(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;tickEntities()V"))
    private void onBeforeTickEntities(CallbackInfo info) {
        if (this.player != null) {
            Events.BeforeEntitiesTick.trigger();
        }
    }

    @Inject(at = @At("TAIL"), method = "tick()V")
    private void onAfterTick(CallbackInfo info) {
        if (this.isGameLoadFinished()) {
            Events.ClientTickEnd.trigger();
        }
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
    public void onBeforeProcessQueuedPackets(boolean advanceGameTime, CallbackInfo info) {
        Events.BeforeProcessQueuedPackets.trigger();
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V", shift = At.Shift.AFTER))
    public void onAfterProcessQueuedPackets(boolean advanceGameTime, CallbackInfo info) {
        Events.AfterProcessQueuedPackets.trigger();
    }

    @Inject(at = @At("TAIL"), method = "runTick")
    private void onRunTickEnd(boolean advanceGameTime, CallbackInfo info) {
        Events.InternalMainLoopFrameEnd.trigger();
        Events.MainLoopFrameEnd.trigger();
    }

    @Inject(
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;resetData()V", shift = At.Shift.AFTER),
            method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V")
    private void onPlayerLoggingOut(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo info) {
        Events.ClientPlayerLoggingOut.trigger();
    }

    @Unique
    private boolean triggerDimensionChange_CU;

    @Inject(at = @At("HEAD"), method = "setLevel")
    private void onBeforeSetLevel(ClientLevel level, CallbackInfo info) {
        if (this.level != null) {
            Events.LevelUnload.trigger();
            triggerDimensionChange_CU = true;
        }
    }

    @Inject(at = @At("TAIL"), method = "setLevel")
    private void onAfterSetLevel(ClientLevel level, CallbackInfo info) {
        if (triggerDimensionChange_CU) {
            Events.DimensionChange.trigger();
        }
    }

    @Inject(
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;onDisconnected()V", shift = At.Shift.AFTER),
            method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V")
    private void onClearDisconnect(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo info) {
        if (this.level != null) {
            Events.LevelUnload.trigger();
        }
    }

    @Inject(
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;onDisconnected()V"),
            method = "clearClientLevel")
    private void onClearClientLevel(Screen screen, CallbackInfo info) {
        if (this.level != null) {
            Events.LevelUnload.trigger();
        }
    }

    @WrapWithCondition(
            method = "handleKeybinds",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
    private boolean onShouldContinueAttack(Minecraft instance, boolean down) {
        // vanilla would stop module breaking when attack is not held
        return PanicModeState.isActive(PanicModeCategory.AUTOMATION) || !BlockBreaking.INSTANCE.isActive();
    }

    @ModifyExpressionValue(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;screen()Lnet/minecraft/client/gui/screens/Screen;"))
    private Screen onTickScreenPassEvents(Screen screen) {
        return PanicModeState.isActive(PanicModeCategory.MOVEMENT) ? screen : InvMove.INSTANCE.overrideCurrentScreen(screen);
    }

    @Inject(at = @At(value = "TAIL"), method = "resizeGui()V")
    private void onResize(CallbackInfo info) {
        Events.WindowResize.trigger();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void onBeforeStartUseItem(CallbackInfo info) {
        if (!PanicModeState.isActive(PanicModeCategory.AUTOMATION)) AirPlace.INSTANCE.onBeforeStartUseItem();
    }

    @Inject(method = "pick", at = @At("HEAD"))
    private void onBeforePick(float partialTicks, CallbackInfo info) {
        Events.OnBeforePick.trigger();
    }

    @Inject(method = "pick", at = @At("TAIL"))
    private void onAfterPick(float partialTicks, CallbackInfo info) {
        Events.OnAfterPick.trigger();
    }
}