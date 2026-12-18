package com.zergatul.cheatutils.scripting.modules;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.common.LoaderBridge;
import com.zergatul.cheatutils.common.LoaderInputsWorkarounds;
import com.zergatul.cheatutils.mixins.common.accessors.InputConstantsKeyAccessor;
import com.zergatul.scripting.MethodDescription;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@SuppressWarnings("unused")
public class InputApi {

    private static final Minecraft mc = Minecraft.getInstance();

    private final Map<String, InputConstants.Key> keyMap = new HashMap<>();

    public InputApi() {
        LoaderInputsWorkarounds workarounds = LoaderBridge.INSTANCE.getInputsWorkarounds();
        for (InputConstants.Key key : InputConstantsKeyAccessor.getNameMap_CU().values()) {
            if (workarounds != null) {
                keyMap.put(workarounds.getKeyText(key), key);
            } else {
                StringBuilder sb = new StringBuilder();
                key.getDisplayName().visit(cc -> {
                    sb.append(cc);
                    return Optional.empty();
                });
                keyMap.put(sb.toString(), key);
            }
        }
    }

    public boolean isShiftDown() {
        return Screen.hasShiftDown();
    }

    public boolean isControlDown() {
        return Screen.hasControlDown();
    }

    public boolean isAltDown() {
        return Screen.hasAltDown();
    }

    @MethodDescription("""
            Use exactly the same key names you see in Key Binds screen
            """)
    public boolean isKeyDown(String key) {
        if (!mc.isWindowActive()) {
            return false;
        }

        InputConstants.Key inputKey = keyMap.get(key);
        if (inputKey == null) {
            return false;
        }
        if (inputKey.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(mc.getWindow().getWindow(), inputKey.getValue());
        }
        if (inputKey.getType() == InputConstants.Type.MOUSE) {
            return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), inputKey.getValue()) == 1;
        }

        return false;
    }

    @MethodDescription("""
            Low level method to check if key is down by its GLFW code.
            Check https://www.glfw.org/docs/latest/group__keys.html to get exact code for your key.
            """)
    public boolean isKeyboardKeyDown(int code) {
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), code);
    }

    @MethodDescription("""
            Low level method to check if button is down by its GLFW code.
            Check https://www.glfw.org/docs/latest/group__buttons.html for more details.
            """)
    public boolean isMouseKeyDown(int button) {
        return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), button) == 1;
    }
}