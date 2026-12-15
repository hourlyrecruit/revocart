package com.revocart.identity.security;

import com.revocart.identity.config.IdentityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Fixed-window counter for the sensitive authentication endpoints.
 * Counts in Redis when it is reachable so that every instance shares one limit,
 * and falls back to a local counter when Redis is absent or fails.
 */
@Component
public class AuthRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimiter.class);
    private static final String KEY_PREFIX = "m01:ratelimit:";

    private final IdentityProperties properties;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ConcurrentHashMap<String, LocalWindow> localWindows = new ConcurrentHashMap<>();

    public AuthRateLimiter(IdentityProperties properties,
                           ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.properties = properties;
        this.redisTemplateProvider = redisTemplateProvider;
    }

    public Decision reserve(String scope, String clientKey) {
        Duration window = properties.getRateLimit().getWindow();
        int maxRequests = properties.getRateLimit().getMaxRequests();
        String key = KEY_PREFIX + scope + ":" + clientKey;

        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                return reserveInRedis(redisTemplate, key, maxRequests, window);
            } catch (Exception ex) {
                log.warn("Redis rate limit unavailable for scope={}; using the local counter: {}",
                        scope, ex.getMessage());
            }
        }
        return reserveLocally(key, maxRequests, window);
    }

    private Decision reserveInRedis(StringRedisTemplate redisTemplate, String key, int maxRequests, Duration window) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count == null) {
            return new Decision(true, 0);
        }
        if (count == 1) {
            redisTemplate.expire(key, window);
        }
        if (count > maxRequests) {
            Long ttlSeconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            return new Decision(false, ttlSeconds != null && ttlSeconds > 0 ? ttlSeconds : window.toSeconds());
        }
        return new Decision(true, 0);
    }

    private Decision reserveLocally(String key, int maxRequests, Duration window) {
        Instant now = Instant.now();
        LocalWindow updated = localWindows.compute(key, (ignored, current) -> {
            if (current == null || current.resetAt().isBefore(now)) {
                return new LocalWindow(now.plus(window), 1);
            }
            return new LocalWindow(current.resetAt(), current.count() + 1);
        });

        if (updated.count() > maxRequests) {
            long retryAfter = Math.max(1, Duration.between(now, updated.resetAt()).toSeconds());
            return new Decision(false, retryAfter);
        }
        return new Decision(true, 0);
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {
    }

    private record LocalWindow(Instant resetAt, int count) {
    }
}
