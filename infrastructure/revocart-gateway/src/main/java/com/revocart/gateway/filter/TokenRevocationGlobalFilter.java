package com.revocart.gateway.filter;

import com.revocart.gateway.exception.GatewayErrorWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Optional;

/**
 * Rejects access tokens that have been revoked (logout) or whose tokenVersion is stale
 * (account status / permission change) before they reach downstream services.
 * Runs as a gateway GlobalFilter, after Spring Security authenticates the JWT.
 */
@Component
public class TokenRevocationGlobalFilter implements GlobalFilter, Ordered {

    private static final String REVOKED_JTI_PREFIX = "revocart:revoked:jti:";
    private static final String USER_TV_PREFIX = "revocart:usertv:";

    private final ObjectProvider<org.springframework.data.redis.core.ReactiveStringRedisTemplate> redisProvider;
    private final GatewayErrorWriter errorWriter;

    public TokenRevocationGlobalFilter(ObjectProvider<org.springframework.data.redis.core.ReactiveStringRedisTemplate> redisProvider,
                                      GatewayErrorWriter errorWriter) {
        this.redisProvider = redisProvider;
        this.errorWriter = errorWriter;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return errorWriter.write(exchange, HttpStatus.SERVICE_UNAVAILABLE,
                    "AUTH_VALIDATION_UNAVAILABLE", "Token validation infrastructure is unavailable.");
        }
        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(Optional::<JwtAuthenticationToken>of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(auth -> auth.isPresent()
                        ? checkRevocation(exchange, auth.get(), chain, redis)
                        : chain.filter(exchange));
    }

    private Mono<Void> checkRevocation(ServerWebExchange exchange,
                                       JwtAuthenticationToken auth,
                                       GatewayFilterChain chain,
                                       org.springframework.data.redis.core.ReactiveStringRedisTemplate redis) {
        String jti = auth.getToken().getId();
        String userId = auth.getToken().getSubject();
        Integer tokenVersion = auth.getToken().getClaim("tokenVersion") instanceof Number n ? n.intValue() : null;

        Mono<Boolean> revokedJtiMono = (jti == null || jti.isBlank())
                ? Mono.just(false)
                : redis.hasKey(REVOKED_JTI_PREFIX + jti).onErrorReturn(true);

        Mono<Boolean> staleVersion = Mono.just(false);
        if (userId != null && !userId.isBlank() && tokenVersion != null) {
            staleVersion = redis.opsForValue().get(USER_TV_PREFIX + userId)
                    .map(stored -> {
                        try {
                            return !stored.equals(String.valueOf(tokenVersion));
                        } catch (NumberFormatException ignored) {
                            return true;
                        }
                    })
                    .defaultIfEmpty(true)
                    .onErrorReturn(true);
        }

        return Mono.zip(revokedJtiMono.defaultIfEmpty(false), staleVersion)
                .flatMap(tuple -> {
                    if (Boolean.TRUE.equals(tuple.getT1()) || Boolean.TRUE.equals(tuple.getT2())) {
                        return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED,
                                "AUTH_TOKEN_REVOKED", "Access token is no longer valid.");
                    }
                    return chain.filter(exchange);
                });
    }
}