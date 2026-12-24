package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.server.MinecraftServer;
import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import java.util.function.Predicate;

/** Callbacks run on the server thread between ticks, the test waits for the result. */
public final class TestServerContext {

    private final MinecraftServer server;
    private final GameLoop loop;

    TestServerContext(MinecraftServer server, GameLoop loop) {
        this.server = server;
        this.loop = loop;
    }

    public <E extends Throwable> void runOnServer(FailableConsumer<MinecraftServer, E> action) throws E {
        computeOnServer(server -> {
            action.accept(server);
            return null;
        });
    }

    public <T, E extends Throwable> T computeOnServer(FailableFunction<MinecraftServer, T, E> function) throws E {
        loop.assertClientThread();
        return ServerGate.compute(server, () -> {
            try {
                return function.apply(server);
            } catch (Throwable e) {
                throw GameTestRunner.sneakyThrow(e);
            }
        });
    }

    /** Returns number of waited ticks. */
    public int waitFor(Predicate<MinecraftServer> predicate) {
        return waitFor(predicate, ClientGameTestContext.DEFAULT_TIMEOUT);
    }

    public int waitFor(Predicate<MinecraftServer> predicate, int timeout) {
        return loop.waitFor(() -> computeOnServer(predicate::test), timeout);
    }

    /** Runs as the server console, works when commands are disabled in the world. */
    public void runCommand(String command) {
        runOnServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }
}