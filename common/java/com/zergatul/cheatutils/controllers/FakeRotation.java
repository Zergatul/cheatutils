package com.zergatul.cheatutils.controllers;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.utils.Rotation;
import com.zergatul.cheatutils.utils.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class FakeRotation {

    public static final FakeRotation INSTANCE = new FakeRotation();

    private final Minecraft mc = Minecraft.getInstance();
    private boolean fake;
    private boolean interpolate;
    private float serverXRot, serverYRot;
    private float clientXRot, clientYRot;
    private @Nullable Rotation lastSent;

    private FakeRotation() {
        Events.InGameTickStart.add(this::onTickStart);
        Events.BeforeSendPlayerPos.add(this::onBeforeSendPosition);
        Events.AfterSendPlayerPos.add(this::onAfterSendPosition);
        Events.ClientPlayerLoggingOut.add(this::onPlayerLoggingOut);
        Events.DimensionChange.add(this::onDimensionChange);
    }

    public boolean setServerRotation(Vec3 pos) {
        assert mc.player != null;

        Rotation rotation = RotationUtils.getRotation(mc.player.getEyePosition(), pos);
        return setServerRotation(rotation.xRot(), rotation.yRot());
    }

    public boolean setServerRotation(Rotation rotation) {
        return setServerRotation(rotation.xRot(), rotation.yRot());
    }

    public boolean setServerRotation(float xRot, float yRot) {
        if (fake) {
            // other module set rotation
            return false;
        } else {
            fake = true;
            serverXRot = xRot;
            serverYRot = yRot;
            return true;
        }
    }

    /**
     * Rotation used by the last player position send, fake or not. Vanilla skips sending unchanged rotation, so this is
     * the rotation server has, except for server side rotation changes like teleports.
     * @return {@code null} if nothing was sent yet in the current level
     */
    public @Nullable Rotation getLastSentRotation() {
        return lastSent;
    }

    public void interpolateView() {
        interpolate = true;
    }

    public boolean shouldInterpolateView() {
        return interpolate;
    }

    private void onTickStart() {
        interpolate = false;
        // have to reset everything to not run into an issue when player disconnects,
        // and handlers run on another join
        fake = false;
    }

    private void onBeforeSendPosition() {
        assert mc.player != null;

        if (fake) {
            clientXRot = mc.player.getXRot();
            clientYRot = mc.player.getYRot();
            mc.player.setXRot(serverXRot);
            mc.player.setYRot(serverYRot);
        }

        lastSent = new Rotation(mc.player.getXRot(), mc.player.getYRot());
    }

    private void onAfterSendPosition() {
        assert mc.player != null;

        if (!fake) {
            return;
        }

        mc.player.setXRot(clientXRot);
        mc.player.setYRot(clientYRot);
        fake = false;
    }

    private void onPlayerLoggingOut() {
        lastSent = null;
        interpolate = false;
    }

    private void onDimensionChange() {
        lastSent = null;
        interpolate = false;
    }
}