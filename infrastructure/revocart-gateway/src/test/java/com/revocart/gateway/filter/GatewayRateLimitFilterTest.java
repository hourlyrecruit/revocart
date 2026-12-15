package com.revocart.gateway.filter;

import com.revocart.gateway.config.RevocartGatewayProperties;
import com.revocart.gateway.exception.GatewayErrorWriter;
import com.revocart.gateway.ratelimit.InMemoryEdgeRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayRateLimitFilterTest {

    @Test
    void sensitiveOtpEndpointEnforcesConfiguredLimitAndReturns429() {
        RevocartGatewayProperties props = new RevocartGatewayProperties();
        props.getRateLimit().setEnabled(true);
        props.getRateLimit().setDefaultRequestsPerWindow(100);

        RevocartGatewayProperties.EndpointPolicy otpPolicy = new RevocartGatewayProperties.EndpointPolicy();
        otpPolicy.setId("auth-otp");
        otpPolicy.setPathPattern("/api/v1/auth/otp/**");
        otpPolicy.setRequestsPerWindow(2);
        otpPolicy.setWindow(Duration.ofMinutes(1));
        props.getRateLimit().setSensitivePolicies(List.of(otpPolicy));

        GatewayRateLimitWebFilter filter = new GatewayRateLimitWebFilter(
                props,
                new InMemoryEdgeRateLimiter(),
                new GatewayErrorWriter(new ObjectMapper())
        );

        WebFilterChain passChain = exchange -> {
            exchange.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        };

        for (int i = 1; i <= 2; i++) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.post("/api/v1/auth/otp/request")
                            .header("X-Forwarded-For", "203.0.113.10")
            );
            filter.filter(exchange, passChain).block();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("2");
            assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo(String.valueOf(2 - i));
        }

        MockServerWebExchange blockedExchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/otp/request")
                        .header("X-Forwarded-For", "203.0.113.10")
        );
        filter.filter(blockedExchange, passChain).block();

        assertThat(blockedExchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(blockedExchange.getResponse().getHeaders().getFirst("Retry-After")).isNotBlank();
        String body = blockedExchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("RATE_LIMIT_EXCEEDED");
    }
}
