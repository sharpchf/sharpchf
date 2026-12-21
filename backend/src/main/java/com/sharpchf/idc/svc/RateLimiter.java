package com.sharpchf.idc.svc;

import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.Vals;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimiter {
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void hit(String action) {
        String user = Auth.get().account;
        check(action + ":U:" + user, 60, "操作过于频繁，单用户每分钟不超过 60 次");
        String ip = Vals.ip();
        check(action + ":IP:" + ip, 300, "操作过于频繁，单 IP 每分钟不超过 300 次");
    }

    private void check(String key, int limit, String message) {
        long minute = System.currentTimeMillis() / 60000;
        Window w = windows.compute(key, (k, old) -> old == null || old.minute != minute ? new Window(minute) : old);
        if (w.count.incrementAndGet() > limit) {
            throw BizException.of(10001, message);
        }
    }

    private static final class Window {
        final long minute;
        final java.util.concurrent.atomic.AtomicInteger count = new java.util.concurrent.atomic.AtomicInteger();

        Window(long minute) {
            this.minute = minute;
        }
    }
}
