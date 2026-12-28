package com.revocart.identity.security;

import com.revocart.identity.entity.RevokedAccessToken;
import com.revocart.identity.repository.RevokedAccessTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class TokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);

    public static final String REVOKED_JTI_PREFIX = "revocart:revoked:jti:";
    public static final String USER_TOKEN_VERSION_PREFIX = "revocart:usertv:";
    private static final Duration USER_TV_TTL = Duration.ofHours(24);

    private final StringRedisTemplate redis;
    private final RevokedAccessTokenRepository revokedAccessTokenRepository;

    @Autowired
    public TokenRevocationService(ObjectProvider<StringRedisTemplate> redisProvider,
                                 RevokedAccessTokenRepository revokedAccessTokenRepository) {
        this.redis = redisProvider == null ? null : redisProvider.getIfAvailable();
        this.revokedAccessTokenRepository = revokedAccessTokenRepository;
    }

    public void revokeJti(String jti, long ttlSeconds) {
        if (jti == null || jti.isBlank() || ttlSeconds <= 0) {
            return;
        }
        if (redis != null) {
            try {
                redis.opsForValue().set(REVOKED_JTI_PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
            } catch (RuntimeException ex) {
                log.warn("Failed to revoke jti {} in Redis", jti, ex);
            }
        }
        if (revokedAccessTokenRepository != null) {
            try {
                Instant expiresAt = Instant.now().plusSeconds(ttlSeconds);
                revokedAccessTokenRepository.insertIfAbsent(jti, null, expiresAt);
            } catch (RuntimeException ex) {
                log.warn("Failed to persist revoked jti {} in the database", jti, ex);
            }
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
        if (jti == null || jti.isBlank()) {
            return false;
        }
        if (redis != null) {
            try {
                if (Boolean.TRUE.equals(redis.hasKey(REVOKED_JTI_PREFIX + jti))) {
                    return true;
                }
            } catch (RuntimeException ex) {
                log.warn("Failed to check revoked jti {} in Redis", jti, ex);
            }
        }
        if (revokedAccessTokenRepository != null) {
            try {
                return revokedAccessTokenRepository.existsByJtiAndExpiresAtAfter(jti, Instant.now());
            } catch (RuntimeException ex) {
                log.warn("Failed to check revoked jti {} in the database", jti, ex);
                return true;
            }
        }
        return false;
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

    public int purgeExpiredRevokedJtis(int batchSize, int maxBatches) {
        if (revokedAccessTokenRepository == null) {
            return 0;
        }
        int safeBatchSize = Math.max(1, Math.min(batchSize, 1000));
        int safeMaxBatches = Math.max(1, Math.min(maxBatches, 100));
        int totalDeleted = 0;
        for (int batch = 0; batch < safeMaxBatches; batch++) {
            List<RevokedAccessToken> expired = revokedAccessTokenRepository
                    .findTop1000ByExpiresAtBeforeOrderByExpiresAtAsc(Instant.now());
            if (expired.isEmpty()) {
                break;
            }
            int toDelete = Math.min(safeBatchSize, expired.size());
            List<RevokedAccessToken> batchToDelete = expired.subList(0, toDelete);
            revokedAccessTokenRepository.deleteAllInBatch(batchToDelete);
            totalDeleted += batchToDelete.size();
            if (expired.size() < safeBatchSize) {
                break;
            }
        }
        return totalDeleted;
    }
}