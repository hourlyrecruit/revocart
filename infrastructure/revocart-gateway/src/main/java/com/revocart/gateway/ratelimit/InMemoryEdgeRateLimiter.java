package com.revocart.gateway.ratelimit;

import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded fixed-window in-memory rate limiter for local/test usage or Redis fallback.
 */
public class InMemoryEdgeRateLimiter implements EdgeRateLimiter {

    private static final int MAX_TRACKED_KEYS = 20_000;

    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public InMemoryEdgeRateLimiter() {
        this(Clock.systemUTC());
    }

    public InMemoryEdgeRateLimiter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Mono<RateLimitResult> check(String key, int limit, Duration window) {
        long windowMillis = Math.max(window.toMillis(), 1000L);
        long nowMillis = clock.millis();
        long currentBucket = nowMillis / windowMillis;

        if (counters.size() > MAX_TRACKED_KEYS) {
            counters.entrySet().removeIf(entry -> entry.getValue().bucket < currentBucket);
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || existing.bucket != currentBucket) {
                return new WindowCounter(currentBucket);
            }
            return existing;
        });

        int count = counter.count.incrementAndGet();
        boolean allowed = count <= limit;
        int remaining = Math.max(0, limit - count);
        long retryAfterSeconds = allowed ? 0 : Math.max(1L, ((currentBucket + 1) * windowMillis - nowMillis + 999L) / 1000L);

        return Mono.just(new RateLimitResult(allowed, limit, remaining, retryAfterSeconds));
    }

    private static final class WindowCounter {
        private final long bucket;
        private final AtomicInteger count = new AtomicInteger(0);

        private WindowCounter(long bucket) {
            this.bucket = bucket;
        }
    }
}
