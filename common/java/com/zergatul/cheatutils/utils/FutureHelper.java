package com.zergatul.cheatutils.utils;

import java.util.concurrent.Future;

public final class FutureHelper {

    @SuppressWarnings("unchecked")
    public static Future<Void> asVoidFuture(Future<?> future) {
        return (Future<Void>) future;
    }
}