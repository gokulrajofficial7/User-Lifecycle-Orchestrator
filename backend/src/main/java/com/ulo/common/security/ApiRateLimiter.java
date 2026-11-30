package com.ulo.common.security;

import com.ulo.common.exception.RateLimitException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded, concurrency-safe fixed-window in-memory rate limiter for high-risk authenticated endpoints.
 * Limitation: per-JVM-instance only; does not share state across multiple replicas.
 */
@Component
public class ApiRateLimiter {

    private static final int MAX_TRACKED_KEYS = 20_000;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void checkAndConsume(String bucketKey, int maxRequests, long windowSeconds) {
        if (windows.size() >= MAX_TRACKED_KEYS) {
            evictExpired(Instant.now().getEpochSecond(), windowSeconds);
        }
        long now = Instant.now().getEpochSecond();
        Window updated = windows.compute(bucketKey, (k, existing) -> {
            if (existing == null) {
                return new Window(now, 1);
            }
            synchronized (existing) {
                if (now - existing.startEpoch >= windowSeconds) {
                    existing.startEpoch = now;
                    existing.count = 1;
                } else {
                    existing.count++;
                }
                return existing;
            }
        });
        synchronized (updated) {
            if (updated.count > maxRequests) {
                throw new RateLimitException("Rate limit exceeded. Please retry later.");
            }
        }
    }

    private void evictExpired(long now, long windowSeconds) {
        Iterator<Map.Entry<String, Window>> it = windows.entrySet().iterator();
        while (it.hasNext() && windows.size() >= MAX_TRACKED_KEYS) {
            Map.Entry<String, Window> entry = it.next();
            Window w = entry.getValue();
            synchronized (w) {
                if (now - w.startEpoch >= windowSeconds || windows.size() >= MAX_TRACKED_KEYS) {
                    it.remove();
                }
            }
        }
    }

    private static final class Window {
        long startEpoch;
        int count;

        Window(long startEpoch, int count) {
            this.startEpoch = startEpoch;
            this.count = count;
        }
    }
}
