package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.common.events.ContainerScreenCalculateHoveredSlotEvent;
import com.zergatul.cheatutils.common.events.ContainerScreenRenderEvent;
import com.zergatul.cheatutils.configs.modules.ContainerButtonsConfig;
import com.zergatul.cheatutils.modules.automation.ContainerButtons;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreen extends Screen {

    @Shadow
    protected int topPos;

    @Shadow
    protected int leftPos;

    @Final
    @Shadow
    protected int imageWidth;

    protected MixinAbstractContainerScreen(Component component) {
        super(component);
    }

    @Inject(at = @At("TAIL"), method = "init()V")
    private void onInit(CallbackInfo info) {
        if (PanicModeState.isActive(PanicModeCategory.INTERFACE)) return;
        Screen self = this;
        if (!ContainerButtons.INSTANCE.isValidScreen(self)) {
            return;
        }

        ContainerButtonsConfig config = ContainerButtons.INSTANCE.getSettings().get();
        int cursor = this.leftPos + this.imageWidth;
        int space = 4;
        if (config.showTakeAll()) {
            int btnWidth = 72;
            int btnHeight = 20;
            cursor -= btnWidth;
            addRenderableWidget(
                    Button.builder(Component.translatable("button.take.all"), this::onTakeAllPress_CU)
                            .bounds(cursor, this.topPos - btnHeight, btnWidth, btnHeight)
                            .build());
            cursor -= space;
        }
        if (config.showSmartPut()) {
            int btnWidth = 72;
            int btnHeight = 20;
            cursor -= btnWidth;
            addRenderableWidget(
                    Button.builder(Component.translatable("button.smart.put"), this::onSmartPutPress_CU)
                            .bounds(cursor, this.topPos - btnHeight, btnWidth, btnHeight)
                            .build());
            cursor -= space;
        }
        if (config.showDropAll()) {
            int btnWidth = 72;
            int btnHeight = 20;
            cursor -= btnWidth;
            addRenderableWidget(
                    Button.builder(Component.translatable("button.drop.all"), this::onDropAllPress_CU)
                            .bounds(cursor, this.topPos - btnHeight, btnWidth, btnHeight)
                            .build());
        }
    }

    @Inject(at = @At("TAIL"), method = "extractContents")
    private void onAfterRenderContents(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        Events.ContainerScreenAfterRenderContents.trigger(
                new ContainerScreenRenderEvent(
                        (AbstractContainerScreen<?>) (Object) this,
                        graphics,
                        leftPos,
                        topPos,
                        imageWidth));
    }

    @Unique
    private void onTakeAllPress_CU(Button button) {
        if (PanicModeState.isActive(PanicModeCategory.INTERFACE)) return;
        ContainerButtons.INSTANCE.takeAll(false);
    }

    @Unique
    private void onSmartPutPress_CU(Button button) {
        if (PanicModeState.isActive(PanicModeCategory.INTERFACE)) return;
        ContainerButtons.INSTANCE.smartPut();
    }

    @Unique
    private void onDropAllPress_CU(Button button) {
        if (PanicModeState.isActive(PanicModeCategory.INTERFACE)) return;
        ContainerButtons.INSTANCE.dropAll(false);
    }

    @Inject(at = @At("HEAD"), method = "getHoveredSlot", cancellable = true)
    private void onGetHoveredSlot(CallbackInfoReturnable<SlotWidget> info) {
        ContainerScreenCalculateHoveredSlotEvent event = new ContainerScreenCalculateHoveredSlotEvent();
        if (Events.ContainerCalculateHoveredSlot.trigger(event)) {
            info.setReturnValue(event.getSlot());
        }
    }
}