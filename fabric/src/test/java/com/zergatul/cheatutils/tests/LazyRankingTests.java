package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.utils.LazyRanking;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class LazyRankingTests {

    @Test
    public void sameOrderAsStableSortOfScores() {
        // few distinct values, so scores and bounds are often equal
        float[] scores = { -1, 0, 1, 2, 2, 3, 5, 8 };
        float[] slacks = { 0, 0, 0, 0.5f, 1, 4 };
        for (int seed = 0; seed < 1000; seed++) {
            Random random = new Random(seed);
            List<Item> items = new ArrayList<>();
            int count = random.nextInt(30);
            for (int i = 0; i < count; i++) {
                float score = scores[random.nextInt(scores.length)];
                items.add(new Item(i, score, score + slacks[random.nextInt(slacks.length)]));
            }

            List<Item> expected = new ArrayList<>(items.stream().filter(item -> item.score > 0).toList());
            expected.sort(Comparator.comparingDouble(Item::score).reversed());

            List<Item> actual = new ArrayList<>();
            int[] scored = new int[count];
            LazyRanking<Item> ranking = new LazyRanking<>(item -> {
                scored[item.id]++;
                return item.score;
            });
            items.forEach(item -> ranking.add(item, item.bound));
            ranking.forEach(actual::add);

            assertEquals(expected, actual, "seed " + seed);
            for (int i = 0; i < count; i++) {
                assertTrue(scored[i] <= 1, "seed " + seed);
            }
            // ranked items are kept
            assertEquals(expected, toList(ranking), "seed " + seed);
        }
    }

    @Test
    public void scoresOnlyItemsWhichCanBeBest() {
        List<Integer> scored = new ArrayList<>();
        LazyRanking<Item> ranking = new LazyRanking<>(item -> {
            scored.add(item.id);
            return item.score;
        });
        ranking.add(new Item(0, 3, 4), 4);
        // covered, bound is high but score is low
        ranking.add(new Item(1, 1, 10), 10);
        ranking.add(new Item(2, 5, 5), 5);
        ranking.add(new Item(3, 2, 2), 2);

        assertEquals(2, ranking.get(0).id);
        assertEquals(List.of(1, 2), scored);

        assertEquals(0, ranking.get(1).id);
        assertEquals(List.of(1, 2, 0), scored);

        assertEquals(3, ranking.get(2).id);
        assertEquals(1, ranking.get(3).id);
        assertNull(ranking.get(4));
        assertEquals(List.of(1, 2, 0, 3), scored);
    }

    @Test
    public void skipsItemsWithoutPositiveBound() {
        List<Integer> scored = new ArrayList<>();
        LazyRanking<Item> ranking = new LazyRanking<>(item -> {
            scored.add(item.id);
            return item.score;
        });
        ranking.add(new Item(0, 0, 0), 0);
        ranking.add(new Item(1, -1, -1), -1);

        assertNull(ranking.get(0));
        assertFalse(ranking.iterator().hasNext());
        assertEquals(List.of(), scored);
    }

    @Test
    public void clearAllowsNewRanking() {
        LazyRanking<Item> ranking = new LazyRanking<>(Item::score);
        ranking.add(new Item(0, 1, 1), 1);
        assertEquals(0, ranking.get(0).id);
        assertThrows(IllegalStateException.class, () -> ranking.add(new Item(1, 2, 2), 2));

        ranking.clear();
        ranking.add(new Item(2, 2, 2), 2);
        ranking.add(new Item(3, 2, 2), 2);
        assertEquals(List.of(2, 3), toList(ranking).stream().map(Item::id).toList());
    }

    private static List<Item> toList(LazyRanking<Item> ranking) {
        List<Item> list = new ArrayList<>();
        ranking.forEach(list::add);
        return list;
    }

    private record Item(int id, float score, float bound) {}
}