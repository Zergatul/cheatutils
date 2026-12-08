package com.zergatul.cheatutils.utils;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;

/**
 * Orders items by score, best first, and calculates as few scores as possible. Each item comes with an upper bound of
 * its score, which is cheap to calculate. Items are scored in order of their bounds, and scored item is ranked once no
 * item without score can beat it, so getting the best item usually scores only a few items.
 * <p>
 * Order is the same as stable sort of all scores, descending, in order items were added. Items with score 0 or less are
 * not ranked. Score must not be greater than the bound, otherwise order is wrong.
 */
@NullMarked
public final class LazyRanking<T> implements Iterable<T> {

    private static final Comparator<Entry<?>> BY_BOUND = (e1, e2) -> e1.bound != e2.bound ? Float.compare(e2.bound, e1.bound) : Integer.compare(e1.index, e2.index);
    private static final Comparator<Entry<?>> BY_SCORE = (e1, e2) -> e1.score != e2.score ? Float.compare(e2.score, e1.score) : Integer.compare(e1.index, e2.index);

    private final Scorer<T> scorer;
    /** Sorted by bound once ranking starts */
    private final List<Entry<T>> unscored = new ArrayList<>();
    private final PriorityQueue<Entry<T>> scored = new PriorityQueue<>(BY_SCORE);
    private final List<T> ranked = new ArrayList<>();
    private int added;
    /** First item in {@link #unscored} which doesn't have score yet */
    private int next;
    private boolean started;

    public LazyRanking(Scorer<T> scorer) {
        this.scorer = scorer;
    }

    /** Items with bound 0 or less are skipped, their score can't be positive */
    public void add(T item, float bound) {
        if (started) {
            throw new IllegalStateException("Ranking has started");
        }

        int index = added++;
        if (bound > 0) {
            unscored.add(new Entry<>(item, bound, index));
        }
    }

    public void clear() {
        unscored.clear();
        scored.clear();
        ranked.clear();
        added = 0;
        next = 0;
        started = false;
    }

    /** @return item at the rank, best is 0, or {@code null} when fewer items have positive score */
    public @Nullable T get(int rank) {
        while (ranked.size() <= rank) {
            if (!rankNext()) {
                return null;
            }
        }
        return ranked.get(rank);
    }

    /** Ranks items only as far as iteration goes */
    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private int rank;

            @Override
            public boolean hasNext() {
                return get(rank) != null;
            }

            @Override
            public T next() {
                T item = get(rank);
                if (item == null) {
                    throw new NoSuchElementException();
                }
                rank++;
                return item;
            }
        };
    }

    private boolean rankNext() {
        if (!started) {
            unscored.sort(BY_BOUND);
            started = true;
        }

        while (true) {
            Entry<T> best = scored.peek();
            Entry<T> candidate = next < unscored.size() ? unscored.get(next) : null;
            if (best != null && (candidate == null || isAhead(best, candidate))) {
                ranked.add(scored.remove().item);
                return true;
            }
            if (candidate == null) {
                return false;
            }

            next++;
            float score = scorer.score(candidate.item);
            assert score <= candidate.bound : "Score " + score + " is greater than bound " + candidate.bound;
            if (score > 0) {
                candidate.score = score;
                scored.add(candidate);
            }
        }
    }

    /**
     * Item without score can't score more than its bound, and goes first with equal score only when it was added
     * earlier. Other items without score have lower bound or were added later.
     */
    private static boolean isAhead(Entry<?> scored, Entry<?> unscored) {
        return scored.score > unscored.bound || (scored.score == unscored.bound && scored.index < unscored.index);
    }

    @FunctionalInterface
    public interface Scorer<T> {
        float score(T item);
    }

    private static final class Entry<T> {

        private final T item;
        private final float bound;
        /** Order the item was added in */
        private final int index;
        private float score;

        private Entry(T item, float bound, int index) {
            this.item = item;
            this.bound = bound;
            this.index = index;
        }
    }
}