package com.zergatul.cheatutils.utils;

import org.jspecify.annotations.Nullable;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

public class FutureUtils {

    private FutureUtils() {}

    /**
     * Returns result of completed future, or {@code null} if it failed or was cancelled.
     */
    public static <T> @Nullable T getResultOrNull(Future<T> future) {
        if (!future.isDone()) {
            throw new IllegalStateException("Future is not completed");
        }

        try {
            return future.get();
        } catch (ExecutionException | CancellationException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}