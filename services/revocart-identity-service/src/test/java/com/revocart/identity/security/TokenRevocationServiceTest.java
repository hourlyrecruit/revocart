package com.revocart.identity.security;

import com.revocart.identity.repository.RevokedAccessTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenRevocationServiceTest {

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private RevokedAccessTokenRepository repository;

    private static ObjectProvider<StringRedisTemplate> provider(StringRedisTemplate redis) {
        return new ObjectProvider<>() {
            @Override
            public StringRedisTemplate getObject() {
                return redis;
            }

            @Override
            public StringRedisTemplate getObject(Object... args) {
                return redis;
            }

            @Override
            public StringRedisTemplate getIfAvailable() {
                return redis;
            }

            @Override
            public StringRedisTemplate getIfUnique() {
                return redis;
            }

            @Override
            public java.util.stream.Stream<StringRedisTemplate> stream() {
                return redis == null ? java.util.stream.Stream.empty() : java.util.stream.Stream.of(redis);
            }
        };
    }

    @Test
    void repeatedLogoutUsesIdempotentInsert() {
        TokenRevocationService service = new TokenRevocationService(provider(redis), repository);

        service.revokeJti("jti-1", 60);
        service.revokeJti("jti-1", 60);

        verify(repository, times(2)).insertIfAbsent(any(), any(), any());
    }

    @Test
    void databaseFallbackRejectsTokenAfterRedisClear() {
        when(repository.existsByJtiAndExpiresAtAfter("jti-2", Instant.now())).thenReturn(true);
        TokenRevocationService service = new TokenRevocationService(provider(null), repository);

        assertThat(service.isJtiRevoked("jti-2")).isTrue();
    }

    @Test
    void expiredCleanupKeepsActiveTokens() {
        when(repository.findTop1000ByExpiresAtBeforeOrderByExpiresAtAsc(any())).thenReturn(List.of());
        TokenRevocationService service = new TokenRevocationService(provider(null), repository);

        assertThat(service.purgeExpiredRevokedJtis(10, 2)).isZero();
        verify(repository, never()).deleteAllInBatch(any());
    }
}