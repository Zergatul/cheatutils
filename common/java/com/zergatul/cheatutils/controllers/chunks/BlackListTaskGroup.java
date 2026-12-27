package com.zergatul.cheatutils.controllers.chunks;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jspecify.annotations.NullMarked;

// Collects all Block ESP blacklist changes made during one frame
@NullMarked
public class BlackListTaskGroup {

    public boolean clear;
    public final LongOpenHashSet positions = new LongOpenHashSet();

    public void markAdded(long pos) {
        this.positions.add(pos);
    }

    public void markCleared() {
        // Known limitation: positions added earlier in the same frame are discarded, so they stay visible
        // instead of being hidden until rediscovered. Not worth handling for such a rare case.
        this.clear = true;
        this.positions.clear();
    }
}