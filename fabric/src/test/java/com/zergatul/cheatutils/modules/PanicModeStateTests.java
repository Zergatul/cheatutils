package com.zergatul.cheatutils.modules;

import com.zergatul.cheatutils.common.events.C2SPacketEventHandler;
import com.zergatul.cheatutils.configs.modules.PanicModeConfig;
import com.zergatul.cheatutils.common.events.CancelableEventHandler;
import com.zergatul.cheatutils.common.events.ParameterizedEventHandler;
import com.zergatul.cheatutils.common.events.S2CPacketEventHandler;
import com.zergatul.cheatutils.common.events.SimpleCancellableEvent;
import com.zergatul.cheatutils.common.events.SimpleEventHandler;
import com.zergatul.cheatutils.scripting.ScriptExecutionManager;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class PanicModeStateTests {

    @BeforeEach
    public void beforeEach() {
        PanicModeState.configure(PanicModeConfig.defaults());
        PanicModeState.setActive(false);
    }

    @AfterEach
    public void afterEach() {
        PanicModeState.setActive(false);
        PanicModeState.configure(PanicModeConfig.defaults());
    }

    @Test
    public void missingCategoryOptionsDefaultToPausedForLegacyProfiles() {
        PanicModeConfig legacy = new PanicModeConfig(true, true, true, null, null, null, null, null, null, null);

        assertTrue(legacy.pauseVisuals());
        assertTrue(legacy.pauseMovement());
        assertTrue(legacy.pauseCombat());
        assertTrue(legacy.pauseAutomation());
        assertTrue(legacy.pauseWorld());
        assertTrue(legacy.pauseInterface());
        assertTrue(legacy.pauseGeneral());
    }

    @Test
    public void categoriesCanBePausedIndependently() {
        PanicModeState.configure(new PanicModeConfig(
                true, true, true,
                false, true, false, true, false, true, false));
        PanicModeState.setActive(true);

        assertFalse(PanicModeState.shouldPause(PanicModeCategory.VISUALS));
        assertTrue(PanicModeState.shouldPause(PanicModeCategory.MOVEMENT));
        assertFalse(PanicModeState.shouldPause(PanicModeCategory.COMBAT));
        assertTrue(PanicModeState.shouldPause(PanicModeCategory.AUTOMATION));
        assertFalse(PanicModeState.shouldPause(PanicModeCategory.WORLD));
        assertTrue(PanicModeState.shouldPause(PanicModeCategory.INTERFACE));
        assertFalse(PanicModeState.shouldPause(PanicModeCategory.GENERAL));
    }

    @Test
    public void categoryEventRunsWhenItsCategoryIsNotPaused() {
        AtomicInteger calls = new AtomicInteger();
        SimpleEventHandler visuals = new SimpleEventHandler(PanicModeCategory.VISUALS);
        SimpleEventHandler movement = new SimpleEventHandler(PanicModeCategory.MOVEMENT);
        visuals.add(calls::incrementAndGet);
        movement.add(calls::incrementAndGet);

        PanicModeState.configure(new PanicModeConfig(
                true, true, true,
                false, true, true, true, true, true, true));
        PanicModeState.setActive(true);
        visuals.trigger();
        movement.trigger();

        assertEquals(1, calls.get());
    }

    @Test
    public void scriptActivationSuppressesSynchronousAndAsyncPrograms() {
        PanicModeState.configure(new PanicModeConfig(
                true, true, false,
                true, true, true, true, true, true, true));
        PanicModeState.setActive(true);
        AtomicInteger calls = new AtomicInteger();
        ScriptActivation<Runnable> activation = new ScriptActivation<>(
                new ScriptRef(ScriptType.EVENTS),
                () -> calls.incrementAndGet());

        assertTrue(activation.run("test", calls::incrementAndGet));
        assertFalse(activation.test("test", () -> {
            calls.incrementAndGet();
            return true;
        }));
        CompletableFuture<?> execution = activation.execute(() -> {
            calls.incrementAndGet();
            return new CompletableFuture<>();
        });

        assertEquals(0, calls.get());
        assertTrue(execution.isDone());
        assertFalse(execution.isCancelled());
    }

    @Test
    public void existingAsyncExecutionsRemainTrackedWhenCancellationIsDisabled() {
        PanicModeState.configure(new PanicModeConfig(
                true, true, false,
                true, true, true, true, true, true, true));
        PanicModeState.setActive(true);
        CompletableFuture<Void> future = new CompletableFuture<>();
        ScriptRef ref = new ScriptRef(ScriptType.KEYBINDING, "already-running");

        ScriptExecutionManager.INSTANCE.track(ref, future);
        assertFalse(future.isDone());

        PanicModeState.configure(new PanicModeConfig(
                true, true, true,
                true, true, true, true, true, true, true));
        ScriptExecutionManager.INSTANCE.cancelAll();

        assertTrue(future.isCancelled());
    }

    @Test
    public void pausedScriptsDoNotStartAsyncKeybindings() {
        PanicModeState.configure(new PanicModeConfig(
                true, true, false,
                true, true, true, true, true, true, true));
        PanicModeState.setActive(true);
        AtomicInteger starts = new AtomicInteger();

        CompletableFuture<?> result = ScriptExecutionManager.INSTANCE.execute(
                new ScriptRef(ScriptType.KEYBINDING, "panic-test"),
                () -> {
                    starts.incrementAndGet();
                    return new CompletableFuture<>();
                });

        assertEquals(0, starts.get());
        assertTrue(result.isDone());
        assertFalse(result.isCancelled());
    }

    @Test
    public void suspendsSimpleEventsWhileActive() {
        AtomicInteger calls = new AtomicInteger();
        SimpleEventHandler handler = new SimpleEventHandler();
        handler.add(calls::incrementAndGet);

        PanicModeState.setActive(true);
        handler.trigger();

        assertEquals(0, calls.get());
    }

    @Test
    public void resumesEventDispatchAfterPanicModeIsDisabled() {
        AtomicInteger calls = new AtomicInteger();
        SimpleEventHandler handler = new SimpleEventHandler();
        handler.add(calls::incrementAndGet);

        PanicModeState.setActive(true);
        handler.trigger();
        assertEquals(0, calls.get());

        PanicModeState.setActive(false);
        handler.trigger();
        assertEquals(1, calls.get());
    }

    @Test
    public void allowsLifecycleEventsWhileActive() {
        AtomicInteger calls = new AtomicInteger();
        SimpleEventHandler handler = new SimpleEventHandler(true);
        handler.add(calls::incrementAndGet);

        PanicModeState.setActive(true);
        handler.trigger();

        assertEquals(1, calls.get());
    }

    @Test
    public void suspendsParameterizedAndCancelableEventsWhileActive() {
        AtomicInteger calls = new AtomicInteger();
        ParameterizedEventHandler<String> parameterized = new ParameterizedEventHandler<>();
        parameterized.add(value -> calls.incrementAndGet());
        CancelableEventHandler<SimpleCancellableEvent> cancelable = new CancelableEventHandler<>();
        cancelable.add(SimpleCancellableEvent::cancel);
        SimpleCancellableEvent event = new SimpleCancellableEvent();

        PanicModeState.setActive(true);
        parameterized.trigger("value");
        boolean canceled = cancelable.trigger(event);

        assertEquals(0, calls.get());
        assertFalse(canceled);
        assertFalse(event.isCanceled());
    }

    @Test
    public void packetEventsPassThroughWhileActive() {
        AtomicInteger calls = new AtomicInteger();
        C2SPacketEventHandler c2s = new C2SPacketEventHandler();
        c2s.add((connection, packet) -> { calls.incrementAndGet(); return false; });
        S2CPacketEventHandler s2c = new S2CPacketEventHandler();
        s2c.add((listener, packet) -> { calls.incrementAndGet(); return false; });

        PanicModeState.setActive(true);

        assertTrue(c2s.trigger(null, null));
        assertTrue(s2c.trigger(null, null));
        assertEquals(0, calls.get());
    }
}
