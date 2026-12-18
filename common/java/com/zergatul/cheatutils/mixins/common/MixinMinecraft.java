package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.PerformanceConfig;
import com.zergatul.cheatutils.configs.modules.UserNameConfig;
import com.zergatul.cheatutils.controllers.BlockBreaking;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import com.zergatul.cheatutils.modules.hacks.AirPlace;
import com.zergatul.cheatutils.modules.hacks.InvMove;
import com.zergatul.cheatutils.modules.utilities.UserName;
import com.zergatul.cheatutils.modules.visuals.Performance;
import com.zergatul.mixin.WrapInvocationInsideIfCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    public LocalPlayer player;

    @Shadow
    public ClientLevel level;

    @Shadow
    public abstract boolean isWindowActive();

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
        Events.BeforeHandleKeyBindings.trigger();
    }

    @Inject(at = @At("TAIL"), method = "handleKeybinds()V")
    private void onAfterHandleKeyBindings(CallbackInfo info) {
        Events.AfterHandleKeyBindings.trigger();
    }

    @Inject(at = @At("RETURN"), method = "createTitle()Ljava/lang/String;", cancellable = true)
    private void onCreateTitle(CallbackInfoReturnable<String> info) {
        UserNameConfig config = UserName.INSTANCE.getSettings().get();
        if (config.showNameInTitle()) {
            info.setReturnValue(Minecraft.getInstance().getUser().getName() + " - " + info.getReturnValue());
        }
    }

    @Inject(at = @At("HEAD"), method = "getFramerateLimit()I", cancellable = true)
    private void onGetFramerateLimit(CallbackInfoReturnable<Integer> info) {
        PerformanceConfig config = Performance.INSTANCE.getSettings().get();
        if (config.limitBackgroundWindowFps() && !isWindowActive()) {
            info.setReturnValue(config.backgroundWindowFps());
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

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V"))
    public void onBeforeProcessQueuedPackets(boolean advanceGameTime, CallbackInfo info) {
        Events.BeforeProcessQueuedPackets.trigger();
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V", shift = At.Shift.AFTER))
    public void onAfterProcessQueuedPackets(boolean advanceGameTime, CallbackInfo info) {
        Events.AfterProcessQueuedPackets.trigger();
    }

    @Inject(at = @At("TAIL"), method = "runTick")
    private void onRunTickEnd(boolean advanceGameTime, CallbackInfo info) {
        Events.MainLoopFrameEnd.trigger();
    }

    @Inject(
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;resetData()V", shift = At.Shift.AFTER),
            method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V")
    private void onPlayerLoggingOut(Screen screen, boolean keepResourcePacks, CallbackInfo info) {
        Events.ClientPlayerLoggingOut.trigger();
    }

    @Unique
    private boolean triggerDimensionChange_CU;

    @Inject(at = @At("HEAD"), method = "setLevel")
    private void onBeforeSetLevel(ClientLevel level, ReceivingLevelScreen.Reason reason, CallbackInfo info) {
        triggerDimensionChange_CU = this.level != null;
        if (triggerDimensionChange_CU) {
            Events.LevelUnload.trigger();
        }
    }

    @Inject(at = @At("TAIL"), method = "setLevel")
    private void onAfterSetLevel(ClientLevel level, ReceivingLevelScreen.Reason reason, CallbackInfo info) {
        if (triggerDimensionChange_CU) {
            Events.DimensionChange.trigger();
        }
    }

    @Inject(
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateScreenAndTick(Lnet/minecraft/client/gui/screens/Screen;)V", shift = At.Shift.AFTER),
            method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V")
    private void onClearDisconnect(Screen screen, boolean keepResourcePacks, CallbackInfo info) {
        if (this.level != null) {
            Events.LevelUnload.trigger();
        }
    }

    @Inject(
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;onDisconnected()V"),
            method = "clearClientLevel")
    private void onClearClientLevel(Screen screen, CallbackInfo info) {
        if (this.level != null) {
            Events.LevelUnload.trigger();
        }
    }

    @WrapInvocationInsideIfCondition(
            method = "handleKeybinds",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
    private static boolean onShouldContinueAttack(Minecraft instance, boolean down) {
        // vanilla would stop module breaking when attack is not held
        return !BlockBreaking.INSTANCE.isActive();
    }

    @Redirect(
            method = "tick",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;", opcode = Opcodes.GETFIELD, ordinal = 6))
    private Screen onTickScreenPassEvents(Minecraft mc) {
        return InvMove.INSTANCE.overrideCurrentScreen(mc.screen);
    }

    @Inject(at = @At(value = "TAIL"), method = "resizeDisplay()V")
    private void onResize(CallbackInfo info) {
        Events.WindowResize.trigger();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void onBeforeStartUseItem(CallbackInfo info) {
        AirPlace.INSTANCE.onBeforeStartUseItem();
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;releaseAll()V"))
    private void onSetScreenBeforeReleasingAllKeys(Screen screen, CallbackInfo info) {
        InvMove.INSTANCE.onOpenScreenStoreKeys(screen);
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;releaseAll()V", shift = At.Shift.AFTER))
    private void onSetScreenAfterReleasingAllKeys(Screen screen, CallbackInfo info) {
        InvMove.INSTANCE.onOpenScreenRestoreKeys(screen);
    }
}