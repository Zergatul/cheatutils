package com.zergatul.cheatutils.gametest.api.impl;

import com.zergatul.cheatutils.gametest.api.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.MinecraftServer;
import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import java.util.function.Predicate;

final class TestServerContextImpl implements TestServerContext {

    private final net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext delegate;
    private final ClientGameTestContext context;

    TestServerContextImpl(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext delegate, ClientGameTestContext context) {
        this.delegate = delegate;
        this.context = context;
    }

    @Override
    public void runCommand(String command) {
        delegate.runCommand(command);
    }

    @Override
    public <E extends Throwable> void runOnServer(FailableConsumer<MinecraftServer, E> action) throws E {
        delegate.runOnServer(action);
    }

    @Override
    public <T, E extends Throwable> T computeOnServer(FailableFunction<MinecraftServer, T, E> function) throws E {
        return delegate.computeOnServer(function);
    }

    @Override
    public int waitFor(Predicate<MinecraftServer> predicate) {
        return waitFor(predicate, ClientGameTestContext.DEFAULT_TIMEOUT);
    }

    // same as API 6.x, a game test tick runs both the client and the integrated server
    @Override
    public int waitFor(Predicate<MinecraftServer> predicate, int timeout) {
        if (timeout == ClientGameTestContext.NO_TIMEOUT) {
            int ticksWaited = 0;
            while (!computeOnServer(predicate::test)) {
                ticksWaited++;
                context.waitTick();
            }
            return ticksWaited;
        }

        if (timeout <= 0) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        for (int i = 0; i < timeout; i++) {
            if (computeOnServer(predicate::test)) {
                return i;
            }
            context.waitTick();
        }
        if (!computeOnServer(predicate::test)) {
            throw new AssertionError("Timed out waiting for predicate");
        }
        return timeout;
    }
}
