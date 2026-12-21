package com.sharpchf.idc.common;

import java.util.concurrent.atomic.AtomicInteger;

public final class Ids {
    private static final AtomicInteger SEQ = new AtomicInteger();

    private Ids() {}

    public static long next() {
        int s = SEQ.updateAndGet(v -> v >= 999 ? 1 : v + 1);
        return System.currentTimeMillis() * 1000L + s;
    }
}
