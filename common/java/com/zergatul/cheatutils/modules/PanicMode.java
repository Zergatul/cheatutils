package com.zergatul.cheatutils.modules;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.common.IKeyBindingRegistry;
import com.zergatul.cheatutils.modules.scripting.keybindings.KeyBindings;
import com.zergatul.cheatutils.scripting.ScriptExecutionManager;
import com.zergatul.cheatutils.scripting.workspace.ScriptWorkspace;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class PanicMode {

    public static final PanicMode INSTANCE = new PanicMode();

    private final KeyMapping key;

    private PanicMode() {
        this.key = new KeyMapping(
                "key.zergatul.cheatutils.panic_mode",
                InputConstants.UNKNOWN.getValue(),
                KeyBindings.INSTANCE.getCategory());
    }

    public void registerKeyMapping(IKeyBindingRegistry registry) {
        registry.register(key);
    }

    /** Called directly from Minecraft's keybind hook so it remains available while events are suspended. */
    public void handleKeyBinding() {
        while (key.consumeClick()) {
            boolean active = !PanicModeState.isActive();
            PanicModeState.setActive(active);
            if (active) {
                ScriptExecutionManager.INSTANCE.cancelAll();
            } else {
                ScriptWorkspace.INSTANCE.onPanicModeDisabled();
            }
            Minecraft.getInstance().gui.getChat().addMessage(Component.translatable(
                    active
                            ? "message.zergatul.cheatutils.panic_mode.enabled"
                            : "message.zergatul.cheatutils.panic_mode.disabled"));
        }
    }
}
