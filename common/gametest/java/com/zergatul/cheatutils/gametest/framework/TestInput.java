package com.zergatul.cheatutils.gametest.framework;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.mixins.common.accessors.KeyMappingAccessor;
import com.zergatul.cheatutils.mixins.common.accessors.KeyboardHandlerAccessor;
import com.zergatul.cheatutils.mixins.common.accessors.MouseHandlerAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLKeyboard;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Goes through the same handlers as the real input. Real keyboard and mouse are ignored during tests. */
public final class TestInput {

    private static final Set<InputConstants.Key> pressed = new HashSet<>();

    private final Minecraft mc;
    private final ClientGameTestContext context;

    TestInput(Minecraft mc, ClientGameTestContext context) {
        this.mc = mc;
        this.context = context;
    }

    public static boolean isKeyDown(int key) {
        return pressed.contains(InputConstants.Type.KEYBOARD.getOrCreate(key));
    }

    public void holdKey(Function<Options, KeyMapping> mapping) {
        holdKey(getKey(mapping));
    }

    public void holdKey(InputConstants.Key key) {
        if (pressed.add(key)) {
            send(key, InputConstants.PRESS);
        }
    }

    public void releaseKey(Function<Options, KeyMapping> mapping) {
        releaseKey(getKey(mapping));
    }

    public void releaseKey(InputConstants.Key key) {
        if (pressed.remove(key)) {
            send(key, InputConstants.RELEASE);
        }
    }

    /**
     * Takes one tick, the server handles packets sent by the click in the same tick. Releases the key before the tick:
     * only for keys handled as clicks, use {@link #holdKeyFor} for the rest.
     */
    public void pressKey(Function<Options, KeyMapping> mapping) {
        pressKey(getKey(mapping));
    }

    /** Pass one of InputConstants.KEY_* constants. */
    public void pressKey(int key) {
        pressKey(InputConstants.Type.KEYBOARD.getOrCreate(key));
    }

    public void pressKey(InputConstants.Key key) {
        holdKey(key);
        releaseKey(key);
        context.waitTick();
    }

    public void holdKeyFor(Function<Options, KeyMapping> mapping, int ticks) {
        InputConstants.Key key = getKey(mapping);
        holdKey(key);
        context.waitTicks(ticks);
        releaseKey(key);
    }

    public void typeChars(String text) {
        text.codePoints().forEach(codepoint ->
                ((KeyboardHandlerAccessor) mc.keyboardHandler).charTyped_CU(mc.getWindow().handle(), new CharacterEvent(codepoint)));
    }

    public void setCursorPos(double x, double y) {
        MouseHandlerAccessor handler = (MouseHandlerAccessor) mc.mouseHandler;
        handler.onMove_CU(mc.getWindow().handle(), x, y, x - handler.getXPos_CU(), y - handler.getYPos_CU());
    }

    public void lookAt(float yaw, float pitch) {
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
    }

    public void lookAt(BlockPos pos) {
        mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
    }

    void releaseAll() {
        List.copyOf(pressed).forEach(this::releaseKey);
    }

    private void send(InputConstants.Key key, int action) {
        long window = mc.getWindow().handle();
        if (key.getType() == InputConstants.Type.MOUSE) {
            ((MouseHandlerAccessor) mc.mouseHandler).onButton_CU(window, new MouseButtonInfo(key.getValue(), 0), action);
        } else {
            int keycode = SDLKeyboard.SDL_GetKeyFromScancode(key.getValue(), (short) 0, false);
            ((KeyboardHandlerAccessor) mc.keyboardHandler).keyPress_CU(window, action, new KeyEvent(key.getValue(), keycode, 0, false));
        }
    }

    private InputConstants.Key getKey(Function<Options, KeyMapping> mapping) {
        KeyMapping keyMapping = mapping.apply(mc.options);
        InputConstants.Key key = ((KeyMappingAccessor) keyMapping).getKey_CU();
        if (key == InputConstants.UNKNOWN) {
            throw new AssertionError(keyMapping.getName() + " is not bound to a key");
        }
        return key;
    }
}