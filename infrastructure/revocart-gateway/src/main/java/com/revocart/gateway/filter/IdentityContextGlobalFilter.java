package com.revocart.gateway.filter;

import com.revocart.gateway.config.CorrelationIdWebFilter;
import com.revocart.gateway.config.RevocartGatewayProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.stream.Collectors;

/**
 * Strips any client-supplied internal identity headers on every request and propagates
 * verified identity attributes extracted from the authenticated JWT downstream.
 */
@Component
public class IdentityContextGlobalFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLES = "X-User-Roles";
    public static final String HEADER_USER_PERMISSIONS = "X-User-Permissions";
    public static final String HEADER_PARTNER_ID = "X-Partner-Id";
    public static final String HEADER_STAFF_ID = "X-Staff-Id";

    private final RevocartGatewayProperties gatewayProperties;

    public IdentityContextGlobalFilter(RevocartGatewayProperties gatewayProperties) {
        this.gatewayProperties = gatewayProperties;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .ofType(JwtAuthenticationToken.class)
                .map(auth -> buildExchange(exchange, auth))
                .defaultIfEmpty(stripUntrustedHeaders(exchange))
                .flatMap(chain::filter);
    }

    private ServerWebExchange stripUntrustedHeaders(ServerWebExchange exchange) {
        ServerHttpRequest.Builder builder = exchange.getRequest().mutate();
        builder.headers(headers -> gatewayProperties.getSecurity().getStrippedClientHeaders().forEach(headers::remove));
        builder.header(CorrelationIdWebFilter.CORRELATION_ID_HEADER, CorrelationIdWebFilter.resolveCorrelationId(exchange));
        return exchange.mutate().request(builder.build()).build();
    }

    private ServerWebExchange buildExchange(ServerWebExchange exchange, JwtAuthenticationToken auth) {
        ServerHttpRequest.Builder builder = exchange.getRequest().mutate();
        builder.headers(headers -> {
            gatewayProperties.getSecurity().getStrippedClientHeaders().forEach(headers::remove);
            headers.set(CorrelationIdWebFilter.CORRELATION_ID_HEADER, CorrelationIdWebFilter.resolveCorrelationId(exchange));

            String subject = auth.getToken().getSubject();
            if (subject != null && !subject.isBlank()) {
                headers.set(HEADER_USER_ID, subject);
            }

            String roles = auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(a -> a.startsWith("ROLE_"))
                    .map(a -> a.substring("ROLE_".length()))
                    .collect(Collectors.joining(","));
            if (!roles.isBlank()) {
                headers.set(HEADER_USER_ROLES, roles);
            }

            String permissions = auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(a -> !a.startsWith("ROLE_"))
                    .collect(Collectors.joining(","));
            if (!permissions.isBlank()) {
                headers.set(HEADER_USER_PERMISSIONS, permissions);
            }

            String partnerId = auth.getToken().getClaimAsString("partnerId");
            if (partnerId != null && !partnerId.isBlank()) {
                headers.set(HEADER_PARTNER_ID, partnerId);
            }

            String staffId = auth.getToken().getClaimAsString("staffId");
            if (staffId != null && !staffId.isBlank()) {
                headers.set(HEADER_STAFF_ID, staffId);
            }
        });
        return exchange.mutate().request(builder.build()).build();
    }
}
