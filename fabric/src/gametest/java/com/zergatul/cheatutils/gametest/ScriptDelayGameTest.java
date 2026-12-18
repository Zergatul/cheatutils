package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.Config;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.concurrent.LevelUnloadedException;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.scripting.AsyncRunnable;
import com.zergatul.cheatutils.scripting.ScriptCompilerRegistry;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.scripting.compiler.InstanceCompilationResult;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Checks the tick executors behind script delays.
 * {@code delay.ticks} waits for in-game tick ends and {@code delay.clientTicks} for client tick ends.
 * In-game delays still pending when the world closes complete with {@link LevelUnloadedException}.
 */
public class ScriptDelayGameTest implements FabricClientGameTest {

    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        Config config = context.computeOnClient(mc -> ConfigStore.instance.getConfig());
        boolean previous = context.computeOnClient(mc -> config.fullBrightConfig.enabled);
        CompletableFuture<?> pending;

        try {
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                world.getClientWorld().waitForChunksRender();

                diagnostics.step("delay.ticks", () -> checkDelay(diagnostics, config, "ticks"));
                diagnostics.step("delay.clientTicks", () -> checkDelay(diagnostics, config, "clientTicks"));

                pending = context.computeOnClient(mc -> run("await delay.ticks(1000); fullBright.toggle();"));
            }

            diagnostics.step("level unload completes pending delay", () -> {
                context.waitFor(mc -> pending.isDone(), 100);
                Throwable cause = null;
                try {
                    pending.join();
                } catch (CompletionException e) {
                    cause = e.getCause();
                }
                diagnostics.record("cause", String.valueOf(cause));
                if (!(cause instanceof LevelUnloadedException)) {
                    throw new AssertionError("Expected LevelUnloadedException, got " + cause);
                }
            });
        } finally {
            context.runOnClient(mc -> config.fullBrightConfig.enabled = previous);
        }
    }

    private void checkDelay(GameTestDiagnostics diagnostics, Config config, String method) {
        context.runOnClient(mc -> config.fullBrightConfig.enabled = false);
        CompletableFuture<?> future = context.computeOnClient(mc -> run("await delay." + method + "(5); fullBright.toggle();"));
        context.waitTicks(3);
        boolean early = context.computeOnClient(mc -> config.fullBrightConfig.enabled);
        context.waitTicks(4);
        boolean late = context.computeOnClient(mc -> config.fullBrightConfig.enabled);
        diagnostics.record(method, "after3=" + early + " after7=" + late + " done=" + future.isDone());
        context.runOnClient(mc -> config.fullBrightConfig.enabled = false);
        if (early || !late || !future.isDone()) {
            throw new AssertionError("delay." + method + "(5): after 3 ticks " + early + ", after 7 ticks " + late);
        }
    }

    private static CompletableFuture<?> run(String code) {
        InstanceCompilationResult result = ScriptCompilerRegistry.INSTANCE.compile(ScriptType.KEYBINDING, code);
        if (!result.isSuccess()) {
            throw new AssertionError(String.valueOf(result.getDiagnostics()));
        }
        return result.<AsyncRunnable>getProgram().run();
    }
}
