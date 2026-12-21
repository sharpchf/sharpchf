package com.sharpchf.idc.common;

import java.util.UUID;

public final class Trace {
    private static final ThreadLocal<String> CUR = new ThreadLocal<>();

    private Trace() {}

    public static void set(String id) {
        CUR.set(id);
    }

    public static String id() {
        String v = CUR.get();
        return v == null ? "" : v;
    }

    public static String fresh() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    public static void clear() {
        CUR.remove();
    }
}
