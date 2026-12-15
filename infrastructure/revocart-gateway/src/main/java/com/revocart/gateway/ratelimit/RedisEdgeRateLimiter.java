package com.revocart.gateway.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

/**
 * Atomic Redis fixed-window counter rate limiter using Lua INCR+PEXPIRE.
 * Falls back to an in-memory limiter when Redis is unreachable so edge routing remains available.
 */
public class RedisEdgeRateLimiter implements EdgeRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisEdgeRateLimiter.class);

    private static final RedisScript<List> INCREMENT_SCRIPT = RedisScript.of(
            "local count = redis.call('INCR', KEYS[1]) " +
            "if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end " +
            "local ttl = redis.call('PTTL', KEYS[1]) " +
            "return {count, ttl}",
            List.class
    );

    private final ReactiveStringRedisTemplate redisTemplate;
    private final EdgeRateLimiter fallbackLimiter;

    public RedisEdgeRateLimiter(ReactiveStringRedisTemplate redisTemplate, EdgeRateLimiter fallbackLimiter) {
        this.redisTemplate = redisTemplate;
        this.fallbackLimiter = fallbackLimiter;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Mono<RateLimitResult> check(String key, int limit, Duration window) {
        long windowMillis = Math.max(window.toMillis(), 1000L);
        String redisKey = "revocart:gateway:ratelimit:" + key;

        return redisTemplate.execute(INCREMENT_SCRIPT, List.of(redisKey), List.of(String.valueOf(windowMillis)))
                .next()
                .map(result -> {
                    long count = toLong(result.get(0), 1L);
                    long pttl = toLong(result.get(1), windowMillis);
                    boolean allowed = count <= limit;
                    int remaining = (int) Math.max(0L, limit - count);
                    long retryAfterSeconds = allowed ? 0L : Math.max(1L, (pttl + 999L) / 1000L);
                    return new RateLimitResult(allowed, limit, remaining, retryAfterSeconds);
                })
                .onErrorResume(ex -> {
                    log.warn("Redis rate limit check failed ({}); falling back to in-memory limiter", ex.getMessage());
                    return fallbackLimiter.check(key, limit, window);
                });
    }

    private long toLong(Object value, long defaultValue) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(value.toString());
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }
}
