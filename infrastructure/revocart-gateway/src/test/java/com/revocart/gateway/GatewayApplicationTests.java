package com.revocart.gateway;

import com.revocart.gateway.config.CorrelationIdWebFilter;
import com.revocart.gateway.filter.IdentityContextGlobalFilter;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "revocart.gateway.rate-limit.provider=in-memory",
                "revocart.gateway.rate-limit.default-requests-per-window=500"
        }
)
@AutoConfigureWebTestClient
@ActiveProfiles("local")
@Import(GatewayApplicationTests.TestStubConfiguration.class)
class GatewayApplicationTests {

    private static HttpServer downstreamServer;
    private static int downstreamPort;
    private static final AtomicReference<Map<String, List<String>>> LAST_DOWNSTREAM_HEADERS = new AtomicReference<>();

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startStubDownstream() throws IOException {
        downstreamServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstreamPort = downstreamServer.getAddress().getPort();
        downstreamServer.createContext("/api/v1/orders", exchange -> {
            Map<String, List<String>> caseInsensitive = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            caseInsensitive.putAll(exchange.getRequestHeaders());
            LAST_DOWNSTREAM_HEADERS.set(caseInsensitive);
            byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        downstreamServer.start();
    }

    @AfterAll
    static void stopStubDownstream() {
        if (downstreamServer != null) {
            downstreamServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerDownstreamUri(DynamicPropertyRegistry registry) {
        registry.add("REVOCART_ORDER_URI", () -> "http://127.0.0.1:" + downstreamPort);
    }

    @Test
    void healthAndReadinessEndpointsAreAccessibleWithCorrelationHeader() {
        webTestClient.get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(CorrelationIdWebFilter.CORRELATION_ID_HEADER);
    }

    @Test
    void incomingCorrelationIdIsPreserved() {
        String correlationId = "corr-test-12345";
        webTestClient.get()
                .uri("/actuator/info")
                .header(CorrelationIdWebFilter.CORRELATION_ID_HEADER, correlationId)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(CorrelationIdWebFilter.CORRELATION_ID_HEADER, correlationId);
    }

    @Test
    void protectedEndpointWithoutAuthReturnsStructured401() {
        webTestClient.get()
                .uri("/api/v1/orders")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED")
                .jsonPath("$.path").isEqualTo("/api/v1/orders")
                .jsonPath("$.correlationId").isNotEmpty();
    }

    @Test
    void internalEndpointsAreDeniedEvenForAdminJwt() {
        webTestClient.get()
                .uri("/api/v1/internal/inventory/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.status").isEqualTo(403)
                .jsonPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void adminEndpointsRejectBuyerJwtWith403() {
        webTestClient.get()
                .uri("/api/v1/admin/analytics/sales/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer buyer-token")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.status").isEqualTo(403)
                .jsonPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void adminInventoryEndpointsRejectBuyerJwtWith403() {
        webTestClient.post()
                .uri("/api/v1/admin/inventory/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer buyer-token")
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void sellingRequestsAreAccessibleToBuyerRole() {
        webTestClient.get()
                .uri("/api/v1/selling-requests")
                .header(HttpHeaders.AUTHORIZATION, "Bearer buyer-token")
                .exchange()
                .expectStatus().is5xxServerError();
    }

    @Test
    void authenticatedRequestRoutesDownstreamStrippingSpoofedHeadersAndCookies() {
        LAST_DOWNSTREAM_HEADERS.set(null);

        webTestClient.get()
                .uri("/api/v1/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer buyer-token")
                .header(HttpHeaders.COOKIE, "JSESSIONID=secret-cookie")
                .header(IdentityContextGlobalFilter.HEADER_USER_ID, "spoofed-attacker")
                .header(IdentityContextGlobalFilter.HEADER_USER_ROLES, "ADMIN")
                .header("X-Internal-Token", "revocart-local-internal-token")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.ok").isEqualTo(true);

        Map<String, List<String>> forwarded = LAST_DOWNSTREAM_HEADERS.get();
        assertThat(forwarded).isNotNull();
        assertThat(forwarded.get(IdentityContextGlobalFilter.HEADER_USER_ID)).containsExactly("buyer-user-123");
        assertThat(forwarded.get(IdentityContextGlobalFilter.HEADER_USER_ROLES)).containsExactly("BUYER");
        assertThat(forwarded.get(IdentityContextGlobalFilter.HEADER_USER_PERMISSIONS)).containsExactly("ORDER_READ");
        assertThat(forwarded.get(HttpHeaders.COOKIE)).isNull();
        assertThat(forwarded.get("X-Internal-Token")).isNull();
        assertThat(forwarded.get(CorrelationIdWebFilter.CORRELATION_ID_HEADER)).isNotEmpty();
    }

    @Test
    void unavailableDiscoveryTargetReturnsStructured503() {
        webTestClient.get()
                .uri("/api/v1/products/sample-id")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.code").isEqualTo("SERVICE_UNAVAILABLE");
    }

    static class TestStubConfiguration {

        @Bean
        ReactiveJwtDecoder testJwtDecoder() {
            return token -> {
                if ("admin-token".equals(token)) {
                    return Mono.just(buildJwt(token, "admin-user-1", List.of("ADMIN"), List.of("ANALYTICS_SALES_READ")));
                }
                if ("buyer-token".equals(token)) {
                    return Mono.just(buildJwt(token, "buyer-user-123", List.of("BUYER"), List.of("ORDER_READ")));
                }
                return Mono.error(new IllegalArgumentException("Invalid token"));
            };
        }

        private Jwt buildJwt(String tokenValue, String subject, List<String> roles, List<String> permissions) {
            return Jwt.withTokenValue(tokenValue)
                    .header("alg", "none")
                    .subject(subject)
                    .claim("roles", roles)
                    .claim("permissions", permissions)
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .build();
        }
    }
}
