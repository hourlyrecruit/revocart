package com.revocart.identity;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration checks for the identity security defect remediation against a real PostgreSQL
 * instance. Rate limiting is disabled in this context so that each test controls its own attempts.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "revocart.identity.outbox.relay-enabled=false",
                "revocart.identity.kafka.consumer-enabled=false",
                "revocart.identity.rate-limit.enabled=false",
                "revocart.identity.otp.expose-code=true",
                "revocart.identity.otp.max-attempts=3",
                "revocart.http.connect-timeout-ms=200",
                "revocart.http.read-timeout-ms=200"
        }
)
@Testcontainers(disabledWithoutDocker = true)
class IdentitySecurityDefectIT {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String ORIGINAL_PASSWORD = "StrongPassword!123";
    private static final String NEW_PASSWORD = "StrongerPassword!456";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void failedLoginAttemptsPersistAndLockTheAccount() throws Exception {
        String email = uniqueEmail("lockout");
        registerAndActivate(email, ORIGINAL_PASSWORD);

        for (int attempt = 1; attempt <= 5; attempt++) {
            Response response = post("/api/v1/auth/login",
                    Map.of("identifier", email, "password", "WrongPassword!999"), null);
            assertThat(response.status).isEqualTo(401);

            Integer failedCount = jdbcTemplate.queryForObject(
                    "SELECT failed_login_count FROM user_accounts WHERE email = ?", Integer.class, email);
            Integer locked = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM user_accounts WHERE email = ? AND locked_until IS NOT NULL",
                    Integer.class, email);
            if (attempt < 5) {
                assertThat(failedCount).isEqualTo(attempt);
                assertThat(locked).isZero();
            } else {
                assertThat(failedCount).isZero();
                assertThat(locked).isEqualTo(1);
            }
        }

        Response lockedLogin = post("/api/v1/auth/login",
                Map.of("identifier", email, "password", ORIGINAL_PASSWORD), null);
        assertThat(lockedLogin.status).isEqualTo(423);
        assertThat(lockedLogin.body).contains("AUTH_ACCOUNT_LOCKED");
    }

    @Test
    void otpVerifyRejectsPasswordResetPurpose() throws Exception {
        String email = uniqueEmail("otp-purpose");
        registerAndActivate(email, ORIGINAL_PASSWORD);

        Response otpRequest = post("/api/v1/auth/otp/request",
                Map.of("target", email, "channel", "EMAIL", "purpose", "PASSWORD_RESET"), null);
        assertThat(otpRequest.status).isEqualTo(200);
        String code = (String) body(otpRequest).get("devCode");
        assertThat(code).isNotBlank();

        Response verify = post("/api/v1/auth/otp/verify",
                Map.of("target", email, "purpose", "PASSWORD_RESET", "otpCode", code), null);
        assertThat(verify.status).isEqualTo(400);
        assertThat(verify.body).contains("AUTH_OTP_INVALID_OR_EXPIRED");
        assertThat(verify.body).doesNotContain("accessToken");
        assertThat(verify.body).doesNotContain("refreshToken");
    }

    @Test
    void passwordResetRevokesTokensUpdatesHistoryAndRejectsReuse() throws Exception {
        String email = uniqueEmail("reset");
        registerAndActivate(email, ORIGINAL_PASSWORD);

        Response login = post("/api/v1/auth/login",
                Map.of("identifier", email, "password", ORIGINAL_PASSWORD), null);
        assertThat(login.status).isEqualTo(200);
        String oldAccessToken = (String) body(login).get("accessToken");
        String oldRefreshToken = (String) body(login).get("refreshToken");

        Response resetRequest = post("/api/v1/auth/password-reset/request", Map.of("email", email), null);
        assertThat(resetRequest.status).isEqualTo(200);
        String resetCode = (String) body(resetRequest).get("devCode");
        assertThat(resetCode).isNotBlank();

        Response confirm = post("/api/v1/auth/password-reset/confirm",
                Map.of("target", email, "otpCode", resetCode, "newPassword", NEW_PASSWORD), null);
        assertThat(confirm.status).isEqualTo(204);

        assertThat(get("/api/v1/users/me", oldAccessToken).status).isEqualTo(401);
        assertThat(post("/api/v1/auth/token/refresh",
                Map.of("refreshToken", oldRefreshToken), null).status).isEqualTo(401);

        UUID userId = jdbcTemplate.queryForObject(
                "SELECT id FROM user_accounts WHERE email = ?", UUID.class, email);
        List<String> hashes = jdbcTemplate.queryForList(
                "SELECT password_hash FROM password_history WHERE user_id = ? ORDER BY created_at ASC",
                String.class, userId);
        assertThat(hashes).hasSize(2);
        assertThat(passwordEncoder.matches(ORIGINAL_PASSWORD, hashes.get(0))).isTrue();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, hashes.get(1))).isTrue();
        assertThat(hashes.get(1)).isNotEqualTo(hashes.get(0));

        assertThat(post("/api/v1/auth/login",
                Map.of("identifier", email, "password", ORIGINAL_PASSWORD), null).status).isEqualTo(401);
        assertThat(post("/api/v1/auth/login",
                Map.of("identifier", email, "password", NEW_PASSWORD), null).status).isEqualTo(200);

        Response secondResetRequest = post("/api/v1/auth/password-reset/request", Map.of("email", email), null);
        String secondCode = (String) body(secondResetRequest).get("devCode");
        Response reuseAttempt = post("/api/v1/auth/password-reset/confirm",
                Map.of("target", email, "otpCode", secondCode, "newPassword", ORIGINAL_PASSWORD), null);
        assertThat(reuseAttempt.status).isEqualTo(400);
        assertThat(reuseAttempt.body).contains("IDENTITY_PASSWORD_REUSED");
    }

    @Test
    void passwordResetOtpAttemptsAreLimited() throws Exception {
        String email = uniqueEmail("reset-attempts");
        registerAndActivate(email, ORIGINAL_PASSWORD);

        Response resetRequest = post("/api/v1/auth/password-reset/request", Map.of("email", email), null);
        assertThat(resetRequest.status).isEqualTo(200);
        String resetCode = (String) body(resetRequest).get("devCode");
        assertThat(resetCode).isNotBlank();
        String wrongCode = differentCode(resetCode);

        for (int attempt = 1; attempt <= 3; attempt++) {
            Response response = post("/api/v1/auth/password-reset/confirm",
                    Map.of("target", email, "otpCode", wrongCode, "newPassword", NEW_PASSWORD), null);
            assertThat(response.status).isEqualTo(400);
            assertThat(response.body).contains("AUTH_OTP_INVALID_OR_EXPIRED");

            Integer attempts = jdbcTemplate.queryForObject(
                    "SELECT attempts FROM otp_challenges WHERE target = ? AND purpose = 'PASSWORD_RESET' "
                            + "ORDER BY created_at DESC LIMIT 1",
                    Integer.class, email);
            assertThat(attempts).isEqualTo(attempt);
        }

        Response exhausted = post("/api/v1/auth/password-reset/confirm",
                Map.of("target", email, "otpCode", resetCode, "newPassword", NEW_PASSWORD), null);
        assertThat(exhausted.status).isEqualTo(400);
        assertThat(exhausted.body).contains("AUTH_OTP_INVALID_OR_EXPIRED");

        assertThat(post("/api/v1/auth/login",
                Map.of("identifier", email, "password", ORIGINAL_PASSWORD), null).status).isEqualTo(200);
    }

    private void registerAndActivate(String email, String password) throws Exception {
        Response register = post("/api/v1/auth/register", Map.of(
                "fullName", "Security Test",
                "email", email,
                "password", password,
                "requestedRole", "BUYER"), null);
        assertThat(register.status).isEqualTo(201);
        userAccountRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            user.setAccountStatus(AccountStatus.ACTIVE);
            userAccountRepository.save(user);
        });
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private String differentCode(String code) {
        int last = (code.charAt(5) - '0' + 1) % 10;
        return code.substring(0, 5) + last;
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
