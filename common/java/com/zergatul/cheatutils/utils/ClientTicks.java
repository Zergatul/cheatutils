package com.zergatul.cheatutils.utils;

public class ClientTicks {

    private static long count;

    public static long get() {
        return count;
    }

    /** Called at the start of every client tick. */
    public static void increment() {
        count++;
    }
}