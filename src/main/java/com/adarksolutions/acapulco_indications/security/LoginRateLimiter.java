package com.adarksolutions.acapulco_indications.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Bounded, per-process limiter. Reserve attempts before password hashing, including concurrent requests. */
@Component
public class LoginRateLimiter {
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_KEYS = 10_000;
    private final Map<String, Bucket> buckets = new HashMap<>();
    private final Clock clock;

    public LoginRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized void acquire(String email, String address) {
        Instant now = clock.instant();
        buckets.entrySet().removeIf(entry -> !entry.getValue().until.isAfter(now));
        String account = "account:" + TokenService.digest(email);
        String ip = "ip:" + address;
        check(account, 5, now);
        check(ip, 50, now);
        int missing = (buckets.containsKey(account) ? 0 : 1) + (buckets.containsKey(ip) ? 0 : 1);
        if (buckets.size() + missing > MAX_KEYS) {
            throw new LoginThrottledException(WINDOW.toSeconds());
        }
        buckets.computeIfAbsent(account, key -> new Bucket(now.plus(WINDOW))).attempts++;
        buckets.computeIfAbsent(ip, key -> new Bucket(now.plus(WINDOW))).attempts++;
    }

    private void check(String key, int limit, Instant now) {
        Bucket bucket = buckets.get(key);
        if (bucket != null && bucket.attempts >= limit) {
            throw new LoginThrottledException(Math.max(1, Duration.between(now, bucket.until).toSeconds()));
        }
    }

    private static final class Bucket {
        private final Instant until;
        private int attempts;

        private Bucket(Instant until) {
            this.until = until;
        }
    }
}
