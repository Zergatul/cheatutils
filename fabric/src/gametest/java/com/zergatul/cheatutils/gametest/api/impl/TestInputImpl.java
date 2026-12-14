package com.zergatul.cheatutils.gametest.api.impl;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.gametest.api.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.function.Function;

final class TestInputImpl implements TestInput {

    private final net.fabricmc.fabric.api.client.gametest.v1.TestInput delegate;
    private final ClientGameTestContext context;

    TestInputImpl(net.fabricmc.fabric.api.client.gametest.v1.TestInput delegate, ClientGameTestContext context) {
        this.delegate = delegate;
        this.context = context;
    }

    @Override
    public void holdKey(KeyMapping keyBinding) {
        delegate.holdKey(keyBinding);
    }

    @Override
    public void holdKey(Function<Options, KeyMapping> keyBindingGetter) {
        delegate.holdKey(keyBindingGetter);
    }

    @Override
    public void holdKey(InputConstants.Key key) {
        delegate.holdKey(key);
    }

    @Override
    public void holdKey(int keyCode) {
        delegate.holdKey(keyCode);
    }

    @Override
    public void holdMouse(int button) {
        delegate.holdMouse(button);
    }

    @Override
    public void holdControl() {
        delegate.holdControl();
    }

    @Override
    public void holdShift() {
        delegate.holdShift();
    }

    @Override
    public void holdAlt() {
        delegate.holdAlt();
    }

    @Override
    public void releaseKey(KeyMapping keyBinding) {
        delegate.releaseKey(keyBinding);
    }

    @Override
    public void releaseKey(Function<Options, KeyMapping> keyBindingGetter) {
        delegate.releaseKey(keyBindingGetter);
    }

    @Override
    public void releaseKey(InputConstants.Key key) {
        delegate.releaseKey(key);
    }

    @Override
    public void releaseKey(int keyCode) {
        delegate.releaseKey(keyCode);
    }

    @Override
    public void releaseMouse(int button) {
        delegate.releaseMouse(button);
    }

    @Override
    public void releaseControl() {
        delegate.releaseControl();
    }

    @Override
    public void releaseShift() {
        delegate.releaseShift();
    }

    @Override
    public void releaseAlt() {
        delegate.releaseAlt();
    }

    @Override
    public void pressKey(KeyMapping keyBinding) {
        delegate.pressKey(keyBinding);
    }

    @Override
    public void pressKey(Function<Options, KeyMapping> keyBindingGetter) {
        delegate.pressKey(keyBindingGetter);
    }

    @Override
    public void pressKey(InputConstants.Key key) {
        delegate.pressKey(key);
    }

    @Override
    public void pressKey(int keyCode) {
        delegate.pressKey(keyCode);
    }

    @Override
    public void pressMouse(int button) {
        delegate.pressMouse(button);
    }

    @Override
    public void holdKeyFor(KeyMapping keyBinding, int ticks) {
        delegate.holdKeyFor(keyBinding, ticks);
    }

    @Override
    public void holdKeyFor(Function<Options, KeyMapping> keyBindingGetter, int ticks) {
        delegate.holdKeyFor(keyBindingGetter, ticks);
    }

    @Override
    public void holdKeyFor(InputConstants.Key key, int ticks) {
        delegate.holdKeyFor(key, ticks);
    }

    @Override
    public void holdKeyFor(int keyCode, int ticks) {
        delegate.holdKeyFor(keyCode, ticks);
    }

    @Override
    public void holdMouseFor(int button, int ticks) {
        delegate.holdMouseFor(button, ticks);
    }

    @Override
    public void typeChar(int codePoint) {
        delegate.typeChar(codePoint);
    }

    @Override
    public void typeChars(String chars) {
        delegate.typeChars(chars);
    }

    @Override
    public void scroll(double amount) {
        delegate.scroll(amount);
    }

    @Override
    public void scroll(double xAmount, double yAmount) {
        delegate.scroll(xAmount, yAmount);
    }

    @Override
    public void setCursorPos(double x, double y) {
        delegate.setCursorPos(x, y);
    }

    @Override
    public void moveCursor(double deltaX, double deltaY) {
        delegate.moveCursor(deltaX, deltaY);
    }

    @Override
    public void resizeWindow(int width, int height) {
        delegate.resizeWindow(width, height);
    }

    // same as API 6.x

    @Override
    public void lookAt(float yaw, float pitch) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            throw new IllegalArgumentException("yaw and pitch must be finite");
        }
        context.runOnClient(mc -> {
            if (mc.player == null) {
                throw new IllegalStateException("player must be present to look");
            }
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
        });
    }

    @Override
    public void lookAt(BlockPos pos) {
        context.runOnClient(mc -> {
            if (mc.player == null) {
                throw new IllegalStateException("player must be present to look");
            }
            mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
        });
    }
}
