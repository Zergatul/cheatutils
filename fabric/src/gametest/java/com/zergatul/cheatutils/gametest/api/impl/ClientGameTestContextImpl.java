package com.zergatul.cheatutils.gametest.api.impl;

import com.zergatul.cheatutils.gametest.api.TestInput;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.world.TestWorldBuilder;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotComparisonOptions;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;
import org.joml.Vector2i;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ClientGameTestContextImpl implements ClientGameTestContext {

    private final net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext delegate;
    private final TestInput input;

    private ClientGameTestContextImpl(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext delegate) {
        this.delegate = delegate;
        this.input = new TestInputImpl(delegate.getInput(), delegate);
    }

    public static ClientGameTestContext wrap(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext context) {
        return context instanceof ClientGameTestContext wrapped ? wrapped : new ClientGameTestContextImpl(context);
    }

    @Override
    public void waitTick() {
        delegate.waitTick();
    }

    @Override
    public void waitTicks(int ticks) {
        delegate.waitTicks(ticks);
    }

    @Override
    public int waitFor(Predicate<Minecraft> predicate) {
        return delegate.waitFor(predicate);
    }

    @Override
    public int waitFor(Predicate<Minecraft> predicate, int timeout) {
        return delegate.waitFor(predicate, timeout);
    }

    @Override
    public int waitForScreen(@Nullable Class<? extends Screen> screenClass) {
        return delegate.waitForScreen(screenClass);
    }

    @Override
    public void setScreen(Supplier<@Nullable Screen> screen) {
        delegate.setScreen(screen);
    }

    @Override
    public void clickScreenButton(String translationKey) {
        delegate.clickScreenButton(translationKey);
    }

    @Override
    public boolean tryClickScreenButton(String translationKey) {
        return delegate.tryClickScreenButton(translationKey);
    }

    @Override
    public Path takeScreenshot(TestScreenshotOptions options) {
        return delegate.takeScreenshot(options);
    }

    @Override
    public void assertScreenshotEquals(TestScreenshotComparisonOptions options) {
        delegate.assertScreenshotEquals(options);
    }

    @Override
    public Vector2i assertScreenshotContains(TestScreenshotComparisonOptions options) {
        return delegate.assertScreenshotContains(options);
    }

    @Override
    public TestInput getInput() {
        return input;
    }

    @Override
    public TestWorldBuilder worldBuilder() {
        return new TestWorldBuilderImpl(delegate.worldBuilder(), delegate);
    }

    @Override
    public void restoreDefaultGameOptions() {
        delegate.restoreDefaultGameOptions();
    }

    @Override
    public <E extends Throwable> void runOnClient(FailableConsumer<Minecraft, E> action) throws E {
        delegate.runOnClient(action);
    }

    @Override
    public <T, E extends Throwable> T computeOnClient(FailableFunction<Minecraft, T, E> function) throws E {
        return delegate.computeOnClient(function);
    }
}
