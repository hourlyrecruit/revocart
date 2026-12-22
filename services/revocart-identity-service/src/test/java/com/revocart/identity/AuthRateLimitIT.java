package com.revocart.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "revocart.identity.outbox.relay-enabled=false",
                "revocart.identity.kafka.consumer-enabled=false",
                "revocart.identity.rate-limit.max-requests=2",
                "revocart.identity.rate-limit.window=1m"
        }
)
@Testcontainers(disabledWithoutDocker = true)
class AuthRateLimitIT {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int port;

    @Test
    void repeatedLoginAttemptsReturn429() throws Exception {
        for (int attempt = 1; attempt <= 2; attempt++) {
            Response response = post("/api/v1/auth/login",
                    Map.of("identifier", "nobody@example.com", "password", "wrong-password"));
            assertThat(response.status).isEqualTo(401);
        }

        Response limited = post("/api/v1/auth/login",
                Map.of("identifier", "nobody@example.com", "password", "wrong-password"));

        assertThat(limited.status).isEqualTo(429);
        assertThat(limited.body).contains("RATE_LIMIT_EXCEEDED");
        assertThat(limited.retryAfter).isNotBlank();
    }

    @Test
    void repeatedOtpRequestsReturn429() throws Exception {
        Map<String, Object> payload = Map.of(
                "target", "+919800000123",
                "channel", "SMS",
                "purpose", "LOGIN");

        assertThat(post("/api/v1/auth/otp/request", payload).status).isEqualTo(200);
        assertThat(post("/api/v1/auth/otp/request", payload).status).isEqualTo(200);

        Response limited = post("/api/v1/auth/otp/request", payload);

        assertThat(limited.status).isEqualTo(429);
        assertThat(limited.body).contains("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void repeatedPasswordResetRequestsReturn429() throws Exception {
        Map<String, Object> payload = Map.of("email", "missing-reset@example.com");

        assertThat(post("/api/v1/auth/password-reset/request", payload).status).isEqualTo(200);
        assertThat(post("/api/v1/auth/password-reset/request", payload).status).isEqualTo(200);

        Response limited = post("/api/v1/auth/password-reset/request", payload);

        assertThat(limited.status).isEqualTo(429);
        assertThat(limited.body).contains("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void repeatedPasswordResetConfirmAttemptsReturn429() throws Exception {
        Map<String, Object> payload = Map.of(
                "target", "missing-reset@example.com",
                "otpCode", "123456",
                "newPassword", "StrongPassword!456");

        assertThat(post("/api/v1/auth/password-reset/confirm", payload).status).isEqualTo(400);
        assertThat(post("/api/v1/auth/password-reset/confirm", payload).status).isEqualTo(400);

        Response limited = post("/api/v1/auth/password-reset/confirm", payload);

        assertThat(limited.status).isEqualTo(429);
        assertThat(limited.body).contains("RATE_LIMIT_EXCEEDED");
    }

    private Response post(String path, Map<String, Object> payload) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body(),
                response.headers().firstValue(HttpHeaders.RETRY_AFTER).orElse(""));
    }

    private record Response(int status, String body, String retryAfter) {
    }
}
