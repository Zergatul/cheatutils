package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.Config;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.scripting.Root;
import com.zergatul.cheatutils.scripting.ScriptRuntimeFailureHandler;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptSaveResult;
import com.zergatul.cheatutils.scripting.workspace.ScriptWorkspace;

/**
 * Checks script runtime failure handling and {@code CustomToast}, which is a 1.21.1 rewrite
 * (the 1.21.1 toast API and a {@code toast/system} sprite without nine-slice scaling).
 * An events script that throws on every tick is reported once and stops running.
 * Inspect {@code crash-toast.png}: a toast titled "Script crashed" with the module name, the exception and two hint lines.
 * Inspect {@code custom-toast.png}: a toast from {@code ui.toastMessage} with a wrapped three-line message.
 * Both toasts must have an intact border at every edge.
 */
public class ScriptFailureGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        Config config = context.computeOnClient(mc -> ConfigStore.instance.getConfig());
        String previousCode = context.computeOnClient(mc -> config.eventsScriptingConfig.code);
        boolean previousEnabled = context.computeOnClient(mc -> config.eventsScriptingConfig.enabled);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();

            diagnostics.step("events runtime failure is reported once", () -> {
                context.runOnClient(mc -> config.eventsScriptingConfig.enabled = true);
                long before = context.computeOnClient(mc -> ScriptRuntimeFailureHandler.instance.getNotificationHistory().latestId());
                ScriptSaveResult result = context.computeOnClient(mc -> ScriptWorkspace.INSTANCE.get(ScriptType.EVENTS)
                        .save(null, "events.onTickEnd(() => { int zero = 0; int value = 5 / zero; });"));
                if (!result.isSuccess()) {
                    throw new AssertionError("Events script failed to compile: " + result.getDiagnostics());
                }
                context.waitTicks(20);
                ScriptRuntimeFailureHandler.NotificationHistory history =
                        context.computeOnClient(mc -> ScriptRuntimeFailureHandler.instance.getNotificationHistory());
                long count = history.latestId() - before;
                diagnostics.record("notifications", count);
                if (count != 1) {
                    throw new AssertionError("Expected one notification, got " + count);
                }
                ScriptRuntimeFailureHandler.ScriptNotification notification = history.notifications().getFirst();
                diagnostics.record("notification", notification.title() + " | " + notification.message());
                if (!notification.title().equals("Script crashed") || !notification.details().contains("ArithmeticException")) {
                    throw new AssertionError("Unexpected notification " + notification);
                }
                diagnostics.screenshot("crash-toast");
                context.runOnClient(mc -> ScriptWorkspace.INSTANCE.get(ScriptType.EVENTS).save(null, ""));
            });

            diagnostics.step("ui.toastMessage shows a custom toast", () -> {
                // let the crash toast hide
                context.waitTicks(260);
                boolean added = context.computeOnClient(mc -> Root.ui.toastMessage(
                        10,
                        "Custom toast title",
                        "First line of a long custom toast message that should wrap onto several lines here"));
                diagnostics.record("added", added);
                if (!added) {
                    throw new AssertionError("ui.toastMessage returned false");
                }
                context.waitTicks(30);
                diagnostics.screenshot("custom-toast");
            });
        } finally {
            context.runOnClient(mc -> {
                ScriptWorkspace.INSTANCE.get(ScriptType.EVENTS).save(null, previousCode);
                config.eventsScriptingConfig.enabled = previousEnabled;
            });
        }
    }
}
