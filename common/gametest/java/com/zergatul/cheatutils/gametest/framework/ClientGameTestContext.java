package com.zergatul.cheatutils.gametest.framework;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.SettingHandle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ClientGameTestContext {

    static final int DEFAULT_TIMEOUT = 200;

    private final Minecraft mc;
    private final GameLoop loop;
    private final TestInput input;
    private final List<Runnable> restoreActions = new ArrayList<>();

    ClientGameTestContext(Minecraft mc, GameLoop loop) {
        this.mc = mc;
        this.loop = loop;
        this.input = new TestInput(mc, this);
    }

    /** Runs one client tick with one rendered frame, then one server tick. Packets sent by one side reach another. */
    public void waitTick() {
        loop.tick();
    }

    public void waitTicks(int ticks) {
        for (int i = 0; i < ticks; i++) {
            loop.tick();
        }
    }

    /**
     * By default, one frame is rendered after each tick, with partial tick equal to 1. Pass bigger number to check
     * interpolation: with 4 frames per tick partial ticks are 0.25, 0.5, 0.75 and 1. Resets after the test.
     */
    public void setFramesPerTick(int frames) {
        loop.setFramesPerTick(frames);
    }

    /**
     * Safe for HTTP requests, chunk loading and other threads: fails after both 200 ticks and 10 real seconds, which
     * can be thousands of ticks. Returns number of waited ticks.
     */
    public int waitFor(Predicate<Minecraft> predicate) {
        return loop.waitForAsync(() -> predicate.test(mc), DEFAULT_TIMEOUT);
    }

    /** Fails after exactly the specified number of ticks. Not for conditions which depend on other threads. */
    public int waitFor(Predicate<Minecraft> predicate, int timeout) {
        return loop.waitForTicks(() -> predicate.test(mc), timeout);
    }

    /** Test already runs on the client thread. This only scopes access to Minecraft instance. */
    public <E extends Throwable> void runOnClient(FailableConsumer<Minecraft, E> action) throws E {
        loop.assertClientThread();
        action.accept(mc);
    }

    public <T, E extends Throwable> T computeOnClient(FailableFunction<Minecraft, T, E> function) throws E {
        loop.assertClientThread();
        return function.apply(mc);
    }

    /**
     * Restores current value of module settings when the test ends, even if it fails. Call it before changing them.
     * Doesn't compile scripts: if the test saves a script, it should save the previous one back in finally.
     */
    public <T extends ImmutableConfig> void restoreAfterTest(SettingHandle<T> settings) {
        T previous = settings.get();
        restoreActions.add(() -> settings.set(previous));
    }

    void restoreSettings() {
        restoreActions.reversed().forEach(Runnable::run);
    }

    public TestInput getInput() {
        return input;
    }

    public TestWorldBuilder worldBuilder() {
        return new TestWorldBuilder(mc, loop);
    }

    public void setScreen(Supplier<Screen> screen) {
        loop.assertClientThread();
        mc.gui.setScreen(screen.get());
    }

    /** Pass null to wait until there is no screen. */
    public int waitForScreen(Class<? extends Screen> type) {
        return waitFor(mc -> type == null ? mc.gui.screen() == null : type.isInstance(mc.gui.screen()));
    }

    public void clickScreenButton(String translationKey) {
        loop.assertClientThread();
        String text = Component.translatable(translationKey).getString();
        Screen screen = mc.gui.screen();
        if (screen != null) {
            for (GuiEventListener child : screen.children()) {
                if (child instanceof Button button && button.getMessage().getString().equals(text)) {
                    button.onPress(new KeyEvent(0, 0, 0, false));
                    return;
                }
            }
        }
        throw new AssertionError("Cannot find button \"" + text + "\" on " + (screen == null ? "empty screen" : screen.getClass().getName()));
    }

    /** Renders current state without advancing ticks. Returns path to the PNG file. */
    public Path takeScreenshot(String name) {
        return loop.takeScreenshot(name);
    }
}