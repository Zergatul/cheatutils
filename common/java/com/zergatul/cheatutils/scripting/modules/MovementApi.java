package com.zergatul.cheatutils.scripting.modules;

import com.zergatul.cheatutils.modules.hacks.Movement;
import com.zergatul.cheatutils.scripting.ApiVisibility;
import com.zergatul.cheatutils.scripting.ApiType;
import com.zergatul.cheatutils.configs.modules.MovementHackConfig;

import java.util.function.UnaryOperator;

@SuppressWarnings("unused")
public class MovementApi {

    public double getJumpFactor() {
        return getConfig().jumpHeightFactor();
    }

    public double getSpeedMultiplierFactor() {
        return getConfig().inputVectorFactor();
    }

    public boolean isOverrideJumpHeightEnabled() {
        return getConfig().scaleJumpHeight();
    }

    public boolean isSpeedMultiplierEnabled() {
        return getConfig().scaleInputVector();
    }

    public boolean isAntiKnockbackEnabled() {
        return getConfig().antiKnockback();
    }

    public boolean isAntiPushEnabled() {
        return getConfig().antiPush();
    }

    @ApiVisibility(ApiType.UPDATE)
    public void setJumpFactor(double value) {
        update(c -> c.withJumpHeightFactor(value));
    }

    @ApiVisibility(ApiType.UPDATE)
    public void setSpeedMultiplierFactor(double value) {
        update(c -> c.withInputVectorFactor(value));
    }

    @ApiVisibility(ApiType.UPDATE)
    public void toggleOverrideJumpHeight() {
        update(c -> c.withScaleJumpHeight(!c.scaleJumpHeight()));
    }

    @ApiVisibility(ApiType.UPDATE)
    public void toggleSpeedMultiplier() {
        update(c -> c.withScaleInputVector(!c.scaleInputVector()));
    }

    @ApiVisibility(ApiType.UPDATE)
    public void toggleAntiKnockback() {
        update(c -> c.withAntiKnockback(!c.antiKnockback()));
    }

    @ApiVisibility(ApiType.UPDATE)
    public void toggleAntiPush() {
        update(c -> c.withAntiKnockback(!c.antiKnockback()));
    }

    private void update(UnaryOperator<MovementHackConfig> consumer) {
        Movement.INSTANCE.getSettings().update(consumer);
    }

    private MovementHackConfig getConfig() {
        return Movement.INSTANCE.getSettings().get();
    }
}