package com.zergatul.cheatutils.common.events;

import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class S2CPacketEventHandler {

    private final boolean runDuringPanic;
    private final PanicModeCategory category;

    public S2CPacketEventHandler() { this(PanicModeCategory.AUTOMATION); }

    public S2CPacketEventHandler(boolean runDuringPanic) {
        this.runDuringPanic = runDuringPanic;
        this.category = PanicModeCategory.AUTOMATION;
    }

    public S2CPacketEventHandler(PanicModeCategory category) {
        this.runDuringPanic = false;
        this.category = category;
    }

    private final List<Entry> entries = new ArrayList<>();
    private final List<S2CPacketHandler> handlers = new ArrayList<>();
    private int counter;

    public void add(S2CPacketHandler handler) {
        add(handler, 0);
    }

    public void add(S2CPacketHandler handler, int priority) {
        entries.add(new Entry(handler, priority, counter++));
        Collections.sort(entries);

        handlers.clear();
        entries.stream().map(entry -> entry.handler).forEach(handlers::add);
    }

    public boolean trigger(PacketListener listener, Packet<?> packet) {
        if (!runDuringPanic && PanicModeState.shouldPause(category)) return true;
        for (S2CPacketHandler handler : handlers) {
            if (!handler.handle(listener, packet)) {
                return false;
            }
        }
        return true;
    }

    private record Entry(S2CPacketHandler handler, int priority1, int priority2) implements Comparable<Entry> {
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