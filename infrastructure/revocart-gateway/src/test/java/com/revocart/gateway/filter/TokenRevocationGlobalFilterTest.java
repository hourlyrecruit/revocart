package com.revocart.gateway.filter;

import com.revocart.gateway.exception.GatewayErrorWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenRevocationGlobalFilterTest {

    @Mock
    private ObjectProvider<ReactiveStringRedisTemplate> redisProvider;

    @Mock
    private ReactiveStringRedisTemplate redis;

    @Mock
    private ReactiveValueOperations<String, String> valueOperations;

    private TokenRevocationGlobalFilter filter;

    @BeforeEach
    void setUp() {
        filter = new TokenRevocationGlobalFilter(redisProvider, new GatewayErrorWriter(new ObjectMapper()));
    }

    @Test
    void revokedJtiReturns401() {
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.hasKey("revocart:revoked:jti:jti-1")).thenReturn(Mono.just(true));

        MockServerWebExchange exchange = exchange(token("jti-1", "user-1"));
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("AUTH_TOKEN_REVOKED");
    }

    @Test
    void activeJtiPassesToChain() {
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.hasKey("revocart:revoked:jti:jti-2")).thenReturn(Mono.just(false));

        MockServerWebExchange exchange = exchange(token("jti-2", "user-1"));
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void staleTokenVersionReturns401() {
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.hasKey("revocart:revoked:jti:jti-3")).thenReturn(Mono.just(false));
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("revocart:usertv:user-1")).thenReturn(Mono.just("5"));

        MockServerWebExchange exchange = exchange(tokenWithVersion("jti-3", "user-1", 4));
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("AUTH_TOKEN_REVOKED");
    }

    private MockServerWebExchange exchange(Jwt jwt) {
        JwtAuthenticationToken auth = new JwtAuthenticationToken(jwt, List.of(), jwt.getSubject());
        return MockServerWebExchange.builder(MockServerHttpRequest.get("/api/v1/users/me"))
                .principal(auth)
                .build();
    }

    private Jwt token(String jti, String subject) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("jti", jti)
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }

    @Test
    void redisUnavailableReturns503() {
        when(redisProvider.getIfAvailable()).thenReturn(null);

        MockServerWebExchange exchange = exchange(token("jti-9", "user-1"));
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("AUTH_VALIDATION_UNAVAILABLE");
    }

    @Test
    void redisErrorFailsClosed() {
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.hasKey("revocart:revoked:jti:jti-10")).thenReturn(Mono.error(new RuntimeException("redis down")));

        MockServerWebExchange exchange = exchange(token("jti-10", "user-1"));
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void missingRedisTokenVersionRejectsToken() {
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.hasKey("revocart:revoked:jti:jti-11")).thenReturn(Mono.just(false));
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("revocart:usertv:user-1")).thenReturn(Mono.empty());

        MockServerWebExchange exchange = exchange(tokenWithVersion("jti-11", "user-1", 4));
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private Jwt tokenWithVersion(String jti, String subject, int tokenVersion) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("jti", jti)
                .subject(subject)
                .claim("tokenVersion", tokenVersion)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
