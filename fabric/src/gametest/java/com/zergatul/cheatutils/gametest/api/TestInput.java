package com.zergatul.cheatutils.gametest.api;

import net.minecraft.core.BlockPos;

public interface TestInput extends net.fabricmc.fabric.api.client.gametest.v1.TestInput {

    /**
     * Sets the player view rotation to the given yaw and pitch.
     *
     * @param yaw The yaw to look at
     * @param pitch The pitch to look at
     * @see #lookAt(BlockPos)
     */
    void lookAt(float yaw, float pitch);

    /**
     * Sets the player view rotation to look at the center of the given block position.
     *
     * @param pos The block position to look at
     * @see #lookAt(float, float)
     */
    void lookAt(BlockPos pos);
}
