package com.zergatul.cheatutils.common.events;

import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public class CancelableEventHandler<T extends CancelableEvent> {

    private final boolean runDuringPanic;
    private final PanicModeCategory category;

    public CancelableEventHandler() { this(PanicModeCategory.GENERAL); }

    public CancelableEventHandler(boolean runDuringPanic) {
        this.runDuringPanic = runDuringPanic;
        this.category = PanicModeCategory.GENERAL;
    }

    public CancelableEventHandler(PanicModeCategory category) {
        this.runDuringPanic = false;
        this.category = category;
    }

    private final List<Entry<T>> entries = new ArrayList<>();
    private final List<Consumer<T>> handlers = new ArrayList<>();
    private int counter;

    public void add(Consumer<T> handler) {
        add(handler, 0);
    }

    /**
     *
     * @param handler  Passed function that is added to the Event list
     * @param priority Defaults to 0 when not passed.
     *                 Events are executed in ascending order of their priority.
     *                 If multiple functions have the same priority, it follows the order it was added <br>
     *                 <br>
     *                 Example execution order:
     *                 {@code Priority 1 -> Priority 2}
     */
    public void add(Consumer<T> handler, int priority) {
        entries.add(new Entry<>(handler, priority, counter++));
        Collections.sort(entries);

        handlers.clear();
        entries.stream().map(entry -> entry.handler).forEach(handlers::add);
    }

    public boolean trigger(T parameter) {
        if (!runDuringPanic && PanicModeState.shouldPause(category)) return false;
        for (Consumer<T> handler : handlers) {
            handler.accept(parameter);
            if (parameter.isCanceled()) {
                return true;
            }
        }
        return false;
    }

    private record Entry<T>(Consumer<T> handler, int priority1, int priority2) implements Comparable<Entry<T>> {
        @Override
        public int compareTo(@NotNull Entry other) {
            int result = Integer.compare(priority1, other.priority1);
            if (result != 0) {
                return result;
            } else {
                return Integer.compare(priority2, other.priority2);
            }
        }
    }
}