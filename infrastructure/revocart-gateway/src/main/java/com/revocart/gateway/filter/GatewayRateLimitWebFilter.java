package com.revocart.gateway.filter;

import com.revocart.gateway.config.RevocartGatewayProperties;
import com.revocart.gateway.exception.GatewayErrorWriter;
import com.revocart.gateway.ratelimit.EdgeRateLimiter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;

/**
 * Enforces edge rate limiting with stricter policies for auth, OTP, KYC, checkout, and payment endpoints.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class GatewayRateLimitWebFilter implements WebFilter {

    private static final PathPatternParser PATTERN_PARSER = new PathPatternParser();

    private final RevocartGatewayProperties gatewayProperties;
    private final EdgeRateLimiter rateLimiter;
    private final GatewayErrorWriter errorWriter;
    private final List<CompiledPolicy> compiledPolicies;

    public GatewayRateLimitWebFilter(RevocartGatewayProperties gatewayProperties,
                                     EdgeRateLimiter rateLimiter,
                                     GatewayErrorWriter errorWriter) {
        this.gatewayProperties = gatewayProperties;
        this.rateLimiter = rateLimiter;
        this.errorWriter = errorWriter;
        this.compiledPolicies = gatewayProperties.getRateLimit().getSensitivePolicies().stream()
                .filter(p -> p.getPathPattern() != null && !p.getPathPattern().isBlank())
                .map(p -> new CompiledPolicy(
                        p.getId() != null ? p.getId() : p.getPathPattern(),
                        PATTERN_PARSER.parse(p.getPathPattern()),
                        p.getRequestsPerWindow(),
                        p.getWindow()))
                .toList();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!gatewayProperties.getRateLimit().isEnabled()) {
            return chain.filter(exchange);
        }

        String path = exchange.getRequest().getPath().value();
        if (path.startsWith("/actuator/") || path.startsWith("/swagger-ui") || path.startsWith("/v3/api-docs")) {
            return chain.filter(exchange);
        }

        PolicyMatch match = resolvePolicy(exchange.getRequest().getPath().pathWithinApplication());
        String clientKey = resolveClientKey(exchange);
        String bucketKey = match.policyId() + ":" + clientKey;

        return rateLimiter.check(bucketKey, match.limit(), match.window())
                .flatMap(result -> {
                    exchange.getResponse().getHeaders().set("X-RateLimit-Limit", String.valueOf(result.limit()));
                    exchange.getResponse().getHeaders().set("X-RateLimit-Remaining", String.valueOf(result.remaining()));
                    if (!result.allowed()) {
                        exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(result.retryAfterSeconds()));
                        return errorWriter.write(exchange, HttpStatus.TOO_MANY_REQUESTS,
                                "RATE_LIMIT_EXCEEDED", "Too many requests. Please retry after a short delay.");
                    }
                    return chain.filter(exchange);
                });
    }

    private PolicyMatch resolvePolicy(PathContainer path) {
        for (CompiledPolicy policy : compiledPolicies) {
            if (policy.pattern.matches(path)) {
                return new PolicyMatch(policy.id, policy.limit, policy.window);
            }
        }
        return new PolicyMatch(
                "default",
                gatewayProperties.getRateLimit().getDefaultRequestsPerWindow(),
                gatewayProperties.getRateLimit().getDefaultWindow()
        );
    }

    private String resolveClientKey(ServerWebExchange exchange) {
        String forwardedFor = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        return remote != null && remote.getAddress() != null
                ? remote.getAddress().getHostAddress()
                : "unknown";
    }

    private record CompiledPolicy(String id, PathPattern pattern, int limit, Duration window) {
    }

    private record PolicyMatch(String policyId, int limit, Duration window) {
    }
}
