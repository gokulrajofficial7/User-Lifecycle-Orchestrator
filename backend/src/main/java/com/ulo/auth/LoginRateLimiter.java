package com.ulo.auth;

import com.ulo.common.exception.RateLimitException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded, concurrency-safe fixed-window rate limiter for login attempts.
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final int maxAttempts;
    private final long windowSeconds;
    private final ConcurrentHashMap<String, AttemptWindow> windows = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${app.rate-limit.login.max-attempts:5}") int maxAttempts,
            @Value("${app.rate-limit.login.window-seconds:300}") long windowSeconds) {
        this.maxAttempts = maxAttempts;
        this.windowSeconds = windowSeconds;
    }

    public void checkAllowed(String key) {
        AttemptWindow window = windows.get(key);
        if (window == null) {
            return;
        }
        long nowEpoch = Instant.now().getEpochSecond();
        synchronized (window) {
            if (nowEpoch - window.windowStartEpoch >= windowSeconds) {
                windows.remove(key, window);
                return;
            }
            if (window.attempts >= maxAttempts) {
                throw new RateLimitException("Too many login attempts. Please try again later.");
            }
        }
    }

    public void recordFailure(String key) {
        evictIfNeeded();
        long nowEpoch = Instant.now().getEpochSecond();
        windows.compute(key, (k, existing) -> {
            if (existing == null) {
                return new AttemptWindow(nowEpoch, 1);
            }
            synchronized (existing) {
                if (nowEpoch - existing.windowStartEpoch >= windowSeconds) {
                    existing.windowStartEpoch = nowEpoch;
                    existing.attempts = 1;
                } else {
                    existing.attempts++;
                }
                return existing;
            }
        });
    }

    public void reset(String key) {
        windows.remove(key);
    }

    private void evictIfNeeded() {
        if (windows.size() < MAX_TRACKED_KEYS) {
            return;
        }
        long nowEpoch = Instant.now().getEpochSecond();
        Iterator<Map.Entry<String, AttemptWindow>> it = windows.entrySet().iterator();
        while (it.hasNext() && windows.size() >= MAX_TRACKED_KEYS) {
            Map.Entry<String, AttemptWindow> entry = it.next();
            AttemptWindow window = entry.getValue();
            synchronized (window) {
                if (nowEpoch - window.windowStartEpoch >= windowSeconds || windows.size() >= MAX_TRACKED_KEYS) {
                    it.remove();
                }
            }
        }
    }

    private static final class AttemptWindow {
        long windowStartEpoch;
        int attempts;

        AttemptWindow(long windowStartEpoch, int attempts) {
            this.windowStartEpoch = windowStartEpoch;
            this.attempts = attempts;
        }
    }
}
