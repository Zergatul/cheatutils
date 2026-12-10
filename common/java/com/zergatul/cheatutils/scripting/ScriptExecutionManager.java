package com.zergatul.cheatutils.scripting;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Tracks running async scripts, so they can be cancelled when their script is replaced, on a profile switch
 * and on close. Executions start, move and are cancelled on the client thread only, which owns script runtime
 * state. Completions can arrive on any thread, so the bookkeeping is still guarded by this monitor.
 */
public class ScriptExecutionManager {

    public static final ScriptExecutionManager INSTANCE = new ScriptExecutionManager(true);

    private static final int LIFECYCLE_PRIORITY = -100;

    private final Map<ScriptRef, CompletableFuture<?>> namedExecutions = new HashMap<>();
    private final Set<CompletableFuture<?>> anonymousExecutions = new HashSet<>();
    private long cancelAllCount; // guarded by this

    protected ScriptExecutionManager() {
        this(false);
    }

    private ScriptExecutionManager(boolean registerLifecycleHandler) {
        if (registerLifecycleHandler) {
            Events.Close.add(this::cancelAll, LIFECYCLE_PRIORITY);
            // before scripts of the new profile are installed
            Events.ProfileLoaded.add(this::cancelAll, LIFECYCLE_PRIORITY);
        }
    }

    public CompletableFuture<?> execute(ScriptRef ref, AsyncRunnable script) {
        return execute(ref, script, null);
    }

    public CompletableFuture<?> execute(
            ScriptRef ref,
            AsyncRunnable script,
            @Nullable Consumer<Throwable> onComplete
    ) {
        ClientThread.assertCurrent();
        Objects.requireNonNull(ref);
        Objects.requireNonNull(script);

        // Do not start new asynchronous work while Panic Mode is configured to pause scripts.
        if (PanicModeState.shouldBlockScripts()) {
            CompletableFuture<Void> skipped = CompletableFuture.completedFuture(null);
            if (onComplete != null) {
                skipped.whenComplete((result, throwable) -> onComplete.accept(throwable));
            }
            return skipped;
        }

        long cancelAllCountBefore;
        synchronized (this) {
            CompletableFuture<?> current = namedExecutions.get(ref);
            if (current != null && !current.isDone()) {
                return current;
            }
            cancelAllCountBefore = cancelAllCount;
        }

        // user code runs synchronously until its first await, so never under the manager monitor
        CompletableFuture<?> future = Objects.requireNonNull(script.run(), "Async script returned a null future.");

        CompletableFuture<?> previous = null;
        boolean cancelled;
        synchronized (this) {
            cancelled = cancelAllCount != cancelAllCountBefore;
            if (!cancelled) {
                previous = namedExecutions.put(ref, future);
            }
        }

        if (cancelled) {
            // cancelAll() ran inside the script's synchronous start
            future.cancel(false);
        } else {
            if (previous != null && previous != future) {
                previous.cancel(false);
            }
            future.whenComplete((result, throwable) -> removeIfCurrent(ref, future));
        }
        if (onComplete != null) {
            future.whenComplete((result, throwable) -> onComplete.accept(throwable));
        }
        return future;
    }

    public CompletableFuture<?> execute(AsyncRunnable script) {
        ClientThread.assertCurrent();
        Objects.requireNonNull(script);

        // Match named executions: a paused script must not begin its synchronous pre-await section either.
        if (PanicModeState.shouldBlockScripts()) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<?> future = Objects.requireNonNull(script.run(), "Async script returned a null future.");
        track(future);
        return future;
    }

    public void track(ScriptRef ref, CompletableFuture<?> future) {
        ClientThread.assertCurrent();
        Objects.requireNonNull(ref);
        Objects.requireNonNull(future);

        if (PanicModeState.shouldCancelAsyncScripts()) {
            future.cancel(false);
            return;
        }

        // If scripts are paused without cancellation, keep tracking the existing execution so a later
        // change to the cancellation option can still stop it.
        CompletableFuture<?> previous;
        synchronized (this) {
            previous = namedExecutions.put(ref, future);
        }

        future.whenComplete((result, throwable) -> removeIfCurrent(ref, future));

        if (previous != null && previous != future) {
            previous.cancel(false);
        }
    }

    private void track(CompletableFuture<?> future) {
        synchronized (this) {
            anonymousExecutions.add(future);
        }
        future.whenComplete((result, throwable) -> removeAnonymous(future));
    }

    public void move(ScriptRef oldRef, ScriptRef newRef) {
        ClientThread.assertCurrent();
        synchronized (this) {
            CompletableFuture<?> future = namedExecutions.remove(oldRef);
            if (future != null) {
                namedExecutions.put(newRef, future);
            }
        }
    }

    public void cancel(ScriptRef ref) {
        ClientThread.assertCurrent();
        Objects.requireNonNull(ref);

        CompletableFuture<?> future;
        synchronized (this) {
            future = namedExecutions.remove(ref);
        }
        if (future != null) {
            future.cancel(false);
        }
    }

    public void cancelAll() {
        ClientThread.assertCurrent();
        Set<CompletableFuture<?>> futures;
        synchronized (this) {
            cancelAllCount++;
            futures = new HashSet<>(namedExecutions.values());
            futures.addAll(anonymousExecutions);
            namedExecutions.clear();
            anonymousExecutions.clear();
        }
        for (CompletableFuture<?> future : futures) {
            future.cancel(false);
        }
    }

    public synchronized boolean isRunning(ScriptRef ref) {
        CompletableFuture<?> future = namedExecutions.get(Objects.requireNonNull(ref));
        return future != null && !future.isDone();
    }

    synchronized int getActiveCount() {
        return namedExecutions.size() + anonymousExecutions.size();
    }

    private synchronized void removeIfCurrent(ScriptRef ref, CompletableFuture<?> future) {
        namedExecutions.remove(ref, future);
    }

    private synchronized void removeAnonymous(CompletableFuture<?> future) {
        anonymousExecutions.remove(future);
    }
}