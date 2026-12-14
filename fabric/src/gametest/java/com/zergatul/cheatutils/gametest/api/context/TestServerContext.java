package com.zergatul.cheatutils.gametest.api.context;

import net.minecraft.server.MinecraftServer;

import java.util.function.Predicate;

public interface TestServerContext extends net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext {

    /**
     * Waits for a predicate to be true. Fails if the predicate is not satisfied after {@link ClientGameTestContext#DEFAULT_TIMEOUT} ticks.
     *
     * @param predicate The predicate to check
     * @return The number of ticks waited
     */
    int waitFor(Predicate<MinecraftServer> predicate);

    /**
     * Waits for a predicate to be true. Fails if the predicate is not satisfied after {@code timeout} ticks. If
     * {@code timeout} is {@link ClientGameTestContext#NO_TIMEOUT}, there is no timeout.
     *
     * @param predicate The predicate to check
     * @param timeout The number of ticks before timing out
     * @return The number of ticks waited
     */
    int waitFor(Predicate<MinecraftServer> predicate, int timeout);
}
