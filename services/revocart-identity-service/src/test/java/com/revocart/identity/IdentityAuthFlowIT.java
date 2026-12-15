package com.revocart.identity;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end identity flow against a real PostgreSQL instance with Flyway migrations applied.
 * Kafka relay and consumer startup are switched off; the transactional outbox rows are still written.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "revocart.identity.outbox.relay-enabled=false",
                "revocart.identity.kafka.consumer-enabled=false"
        }
)
@Testcontainers(disabledWithoutDocker = true)
class IdentityAuthFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registrationLoginProfileAndRefreshRotationWorkEndToEnd() throws Exception {
        String email = "buyer-" + UUID.randomUUID() + "@example.com";
        String password = "StrongPassword!123";

        Response register = post("/api/v1/auth/register", Map.of(
                "fullName", "Aarav Sharma",
                "email", email,
                "phone", "+91987" + (1000000 + (int) (Math.random() * 8999999)),
                "password", password,
                "requestedRole", "BUYER"), null);
        assertThat(register.status).isEqualTo(201);
        assertThat(register.body).contains("PENDING_VERIFICATION");

        Response pendingLogin = post("/api/v1/auth/login",
                Map.of("identifier", email, "password", password), null);
        assertThat(pendingLogin.status).isEqualTo(403);
        assertThat(pendingLogin.body).contains("AUTH_ACCOUNT_NOT_VERIFIED");

        Response badLogin = post("/api/v1/auth/login",
                Map.of("identifier", email, "password", "wrong-password"), null);
        assertThat(badLogin.status).isEqualTo(401);
        assertThat(badLogin.body).contains("AUTH_INVALID_CREDENTIALS");

        activate(email);

        Response login = post("/api/v1/auth/login",
                Map.of("identifier", email, "password", password), null);
        assertThat(login.status).isEqualTo(200);
        String accessToken = (String) body(login).get("accessToken");
        String refreshToken = (String) body(login).get("refreshToken");
        assertThat(accessToken).isNotBlank();
        assertThat(refreshToken).isNotBlank();

        Response me = get("/api/v1/users/me", accessToken);
        assertThat(me.status).isEqualTo(200);
        assertThat(me.body).contains("BUYER");
        assertThat(me.body).contains(email);

        Response refreshed = post("/api/v1/auth/token/refresh",
                Map.of("refreshToken", refreshToken, "deviceInfo", "it-agent"), null);
        assertThat(refreshed.status).isEqualTo(200);
        String rotatedRefreshToken = (String) body(refreshed).get("refreshToken");
        assertThat(rotatedRefreshToken).isNotEqualTo(refreshToken);

        Response replay = post("/api/v1/auth/token/refresh",
                Map.of("refreshToken", refreshToken), null);
        assertThat(replay.status).isEqualTo(401);
        assertThat(replay.body).contains("AUTH_REFRESH_TOKEN_REUSE_DETECTED");

        Response rotatedReplay = post("/api/v1/auth/token/refresh",
                Map.of("refreshToken", rotatedRefreshToken), null);
        assertThat(rotatedReplay.status).isEqualTo(401);
    }

    @Test
    void accessTokenIsRejectedImmediatelyAfterSuspension() throws Exception {
        String email = "suspend-" + UUID.randomUUID() + "@example.com";
        String password = "StrongPassword!123";

        assertThat(post("/api/v1/auth/register", Map.of(
                "fullName", "Aarav Sharma",
                "email", email,
                "password", password,
                "requestedRole", "BUYER"), null).status).isEqualTo(201);
        activate(email);

        Response login = post("/api/v1/auth/login", Map.of("identifier", email, "password", password), null);
        assertThat(login.status).isEqualTo(200);
        String accessToken = (String) body(login).get("accessToken");
        assertThat(get("/api/v1/users/me", accessToken).status).isEqualTo(200);

        userAccountRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            user.setAccountStatus(AccountStatus.SUSPENDED);
            user.setTokenVersion(user.getTokenVersion() + 1);
            userAccountRepository.save(user);
        });

        Response blocked = get("/api/v1/users/me", accessToken);
        assertThat(blocked.status).isEqualTo(401);
        assertThat(blocked.body).contains("UNAUTHORIZED");
    }

    @Test
    void singleSessionLogoutRevokesOnlyThatRefreshToken() throws Exception {
        String email = "logout-" + UUID.randomUUID() + "@example.com";
        String password = "StrongPassword!123";

        assertThat(post("/api/v1/auth/register", Map.of(
                "fullName", "Aarav Sharma",
                "email", email,
                "password", password,
                "requestedRole", "BUYER"), null).status).isEqualTo(201);
        activate(email);

        Response first = post("/api/v1/auth/login", Map.of("identifier", email, "password", password), null);
        Response second = post("/api/v1/auth/login", Map.of("identifier", email, "password", password), null);
        assertThat(first.status).isEqualTo(200);
        assertThat(second.status).isEqualTo(200);

        String firstAccess = (String) body(first).get("accessToken");
        String firstRefresh = (String) body(first).get("refreshToken");
        String secondRefresh = (String) body(second).get("refreshToken");

        Response logout = post("/api/v1/auth/logout",
                Map.of("refreshToken", firstRefresh, "revokeAllSessions", false), firstAccess);
        assertThat(logout.status).isEqualTo(204);

        assertThat(post("/api/v1/auth/token/refresh", Map.of("refreshToken", firstRefresh), null).status)
                .isEqualTo(401);
        assertThat(post("/api/v1/auth/token/refresh", Map.of("refreshToken", secondRefresh), null).status)
                .isEqualTo(200);
    }

    @Test
    void duplicateRegistrationReturns409() throws Exception {
        String email = "duplicate-" + UUID.randomUUID() + "@example.com";
        Map<String, Object> payload = Map.of(
                "fullName", "Aarav Sharma",
                "email", email,
                "password", "StrongPassword!123",
                "requestedRole", "BUYER");

        assertThat(post("/api/v1/auth/register", payload, null).status).isEqualTo(201);

        Response duplicate = post("/api/v1/auth/register", payload, null);
        assertThat(duplicate.status).isEqualTo(409);
        assertThat(duplicate.body).contains("IDENTITY_DUPLICATE_EMAIL_OR_PHONE");
    }

    @Test
    void jwksEndpointPublishesSigningKeys() throws Exception {
        Response response = get("/api/v1/auth/.well-known/jwks.json", null);

        assertThat(response.status).isEqualTo(200);
        assertThat(response.body).contains("\"keys\"");
        assertThat(response.body).contains("\"RS256\"");
    }

    @Test
    void adminEndpointsRejectAnonymousCallers() throws Exception {
        Response response = post("/api/v1/admin/staff-users", Map.of(
                "fullName", "Tech One",
                "email", "tech-" + UUID.randomUUID() + "@example.com",
                "temporaryPassword", "TempPass!123"), null);

        assertThat(response.status).isEqualTo(401);
        assertThat(response.body).contains("UNAUTHORIZED");
    }

    private void activate(String email) {
        userAccountRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            user.setAccountStatus(AccountStatus.ACTIVE);
            userAccountRepository.save(user);
        });
    }

    private Response post(String path, Map<String, Object> payload, String bearerToken) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)));
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        return send(builder.build());
    }

    private Response get(String path, String bearerToken) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        return send(builder.build());
    }

    private Response send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> body(Response response) {
        return objectMapper.readValue(response.body, Map.class);
    }

    private record Response(int status, String body) {
    }
}
