package com.zergatul.cheatutils.modules.hacks;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.configs.InvMoveConfig;
import com.zergatul.cheatutils.mixins.common.accessors.KeyMappingAccessor;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.SimpleModuleConfigWebApi;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public class InvMove implements Module {

    public static final InvMove instance = new InvMove();

    private final Minecraft mc = Minecraft.getInstance();
    private Input storedInputState = Input.EMPTY;

    private InvMove() {
        WebApiRegistry.INSTANCE.register(new WebApi());
    }

    public void onOpenScreenStoreKeys(Screen screen) {
        if (!shouldPassEvents(screen)) {
            return;
        }

        storedInputState = new Input(
                mc.options.keyUp.isDown(),
                mc.options.keyDown.isDown(),
                mc.options.keyLeft.isDown(),
                mc.options.keyRight.isDown(),
                mc.options.keyJump.isDown(),
                mc.options.keyShift.isDown(),
                mc.options.keySprint.isDown());
    }

    public void onOpenScreenRestoreKeys(Screen screen) {
        if (!shouldPassEvents(screen)) {
            return;
        }

        mc.options.keyUp.setDown(storedInputState.forward());
        mc.options.keyDown.setDown(storedInputState.backward());
        mc.options.keyLeft.setDown(storedInputState.left());
        mc.options.keyRight.setDown(storedInputState.right());
        mc.options.keyJump.setDown(storedInputState.jump());
        mc.options.keyShift.setDown(storedInputState.shift());
        mc.options.keySprint.setDown(storedInputState.sprint());
    }

    public void onKeyPress(int action, int keyCode, int scanCode) {
        if (!shouldPassEvents(mc.screen)) {
            return;
        }

        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        if (isContainerScreenKey(key)) {
            return;
        }

        for (KeyMapping mapping : mc.options.keyMappings) {
            // 1.21.1: no keyDebugModifier, F3 is hard-coded in KeyboardHandler
            if (((KeyMappingAccessor) mapping).getKey_CU().equals(key)) {
                mapping.setDown(action != 0);
                if (action != 0) {
                    KeyMappingAccessor accessor = (KeyMappingAccessor) mapping;
                    accessor.setClickCount_CU(accessor.getClickCount_CU() + 1);
                }
            }
        }
    }

    public boolean isContainerScreenKey(InputConstants.Key key) {
        // 1.21.1: no keyDebugModifier
        for (KeyMapping mapping : mc.options.keyMappings) {
            if (isContainerScreenKey(mapping) && ((KeyMappingAccessor) mapping).getKey_CU().equals(key)) {
                return true;
            }
        }

        return false;
    }

    public boolean shouldIgnoreForgeKeyContext(KeyMapping mapping) {
        return shouldIgnoreKeyContext(mapping);
    }

    public boolean shouldIgnoreKeyContext(KeyMapping mapping) {
        return shouldPassEvents(mc.screen) && isRegisteredKeyMapping(mapping);
    }

    public Screen overrideCurrentScreen(Screen screen) {
        if (screen != null && InvMove.instance.shouldPassEvents(screen)) {
            return null;
        } else {
            return screen;
        }
    }

    public boolean shouldPassEvents(Screen screen) {
        return ConfigStore.instance.getConfig().invMoveConfig.enabled && isValidScreen(screen);
    }

    private boolean isValidScreen(Screen screen) {
        return screen instanceof AbstractContainerScreen;
    }

    private boolean isContainerScreenKey(KeyMapping mapping) {
        if (mapping == mc.options.keyInventory) {
            return true;
        }
        if (mapping == mc.options.keyDrop) {
            return true;
        }
        if (mapping == mc.options.keySwapOffhand) {
            return true;
        }
        if (mapping == mc.options.keyPickItem) {
            return true;
        }
        for (KeyMapping hotbarMapping : mc.options.keyHotbarSlots) {
            if (mapping == hotbarMapping) {
                return true;
            }
        }
        return false;
    }

    private boolean isRegisteredKeyMapping(KeyMapping mapping) {
        // 1.21.1: no keyDebugModifier
        for (KeyMapping registered : mc.options.keyMappings) {
            if (registered == mapping) {
                return true;
            }
        }
        return false;
    }

    // 1.21.1: no net.minecraft.world.entity.player.Input
    private record Input(boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean shift, boolean sprint) {
        public static final Input EMPTY = new Input(false, false, false, false, false, false, false);
    }

    private static final class WebApi extends SimpleModuleConfigWebApi<InvMoveConfig> {

        public WebApi() {
            super("inv-move", InvMoveConfig.class);
        }

        @Override
        protected InvMoveConfig getConfig() {
            return ConfigStore.instance.getConfig().invMoveConfig;
        }

        @Override
        protected void setConfig(InvMoveConfig config) {
            ConfigStore.instance.getConfig().invMoveConfig = config;
        }
    }
}