package com.revocart.identity.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Publishes access-token revocation signals to the shared Redis store so the gateway and peer
 * services can reject stale tokens before their natural expiry. Redis is optional: when it is
 * unavailable the local DB tokenVersion checks still apply.
 */
@Component
public class TokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);

    public static final String REVOKED_JTI_PREFIX = "revocart:revoked:jti:";
    public static final String USER_TOKEN_VERSION_PREFIX = "revocart:usertv:";
    private static final Duration USER_TV_TTL = Duration.ofHours(24);

    private final StringRedisTemplate redis;

    public TokenRevocationService(org.springframework.beans.factory.ObjectProvider<StringRedisTemplate> redisProvider) {
        this.redis = redisProvider.getIfAvailable();
    }

    public void revokeJti(String jti, long ttlSeconds) {
        if (redis == null || jti == null || jti.isBlank() || ttlSeconds <= 0) {
            return;
        }
        try {
            redis.opsForValue().set(REVOKED_JTI_PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
        } catch (RuntimeException ex) {
            log.warn("Failed to revoke jti {}", jti, ex);
        }
    }

    public void publishTokenVersion(UUID userId, int tokenVersion) {
        if (redis == null || userId == null) {
            return;
        }
        try {
            redis.opsForValue().set(USER_TOKEN_VERSION_PREFIX + userId, String.valueOf(tokenVersion), USER_TV_TTL);
        } catch (RuntimeException ex) {
            log.warn("Failed to publish tokenVersion for user {}", userId, ex);
        }
    }

    public boolean isJtiRevoked(String jti) {
        if (redis == null || jti == null || jti.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(REVOKED_JTI_PREFIX + jti));
        } catch (RuntimeException ex) {
            log.warn("Failed to check revoked jti {}", jti, ex);
            return false;
        }
    }

    public Integer getUserTokenVersion(UUID userId) {
        if (redis == null || userId == null) {
            return null;
        }
        try {
            String value = redis.opsForValue().get(USER_TOKEN_VERSION_PREFIX + userId);
            if (value == null) {
                return null;
            }
            return Integer.valueOf(value);
        } catch (RuntimeException ex) {
            log.warn("Failed to read tokenVersion for user {}", userId, ex);
            return null;
        }
    }
}