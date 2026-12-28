package com.revocart.identity;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.exception.BootstrapException;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.AdminBootstrapService;
import com.revocart.identity.service.RolePermissionService;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "revocart.identity.outbox.relay-enabled=false",
                "revocart.identity.kafka.consumer-enabled=false",
                "revocart.identity.rate-limit.enabled=false"
        }
)
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AdminBootstrapIT {

    private static final String PASSWORD = "BootstrapPass!123";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AdminBootstrapService adminBootstrapService;

    @Autowired
    private RolePermissionService rolePermissionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int port;

    @Test
    @Order(1)
    void concurrentBootstrapCreatesExactlyOneAdministrator() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Future<Boolean>> attempts = List.of(
                    pool.submit(() -> attemptBootstrap(startGate, "admin-one@example.com", "Admin One")),
                    pool.submit(() -> attemptBootstrap(startGate, "admin-two@example.com", "Admin Two"))
            );
            startGate.countDown();

            int successes = 0;
            for (Future<Boolean> attempt : attempts) {
                if (attempt.get(20, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertThat(successes).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        Integer adminCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.code = 'ADMIN'",
                Integer.class);
        assertThat(adminCount).isEqualTo(1);

        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM identity_audit_logs WHERE action = 'ADMIN_BOOTSTRAPPED'",
                Integer.class);
        assertThat(auditCount).isEqualTo(1);

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM user_accounts WHERE email LIKE 'admin-%'", String.class);
        assertThat(storedHash).isNotEqualTo(PASSWORD).startsWith("$2");
    }

    @Test
    @Order(2)
    void secondBootstrapIsRefused() {
        assertThat(adminEmail()).isNotBlank();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> adminBootstrapService.bootstrap(
                        new BootstrapAdminRequest("another-admin@example.com", PASSWORD, "Second Admin")))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("administrator account already exists");
    }

    @Test
    @Order(3)
    void adminTokenCarriesPermissionsAndPassesMethodSecurity() throws Exception {
        Response login = login();
        assertThat(login.status).isEqualTo(200);
        String accessToken = (String) body(login).get("accessToken");

        String claims = new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]),
                StandardCharsets.UTF_8);
        assertThat(claims).contains("IDENTITY_STAFF_CREATE").contains("\"roles\":[\"ADMIN\"]");
        assertThat(countOccurrences(claims, "IDENTITY_STAFF_CREATE")).isEqualTo(1);

        Response rolePermissions = get("/api/v1/admin/roles/ADMIN/permissions", accessToken);
        assertThat(rolePermissions.status).isEqualTo(200);
        assertThat(rolePermissions.body).contains("IDENTITY_ROLE_PERM_READ");

        Response me = get("/api/v1/users/me", accessToken);
        assertThat(me.status).isEqualTo(200);
    }

    @Test
    @Order(4)
    void rolePermissionChangeRevokesExistingTokens() throws Exception {
        String accessToken = (String) body(login()).get("accessToken");
        assertThat(get("/api/v1/admin/roles/ADMIN/permissions", accessToken).status).isEqualTo(200);

        UUID adminId = UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id FROM user_accounts WHERE email = ?", String.class, adminEmail()));
        rolePermissionService.replacePermissions(adminId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE", "IDENTITY_ROLE_PERM_MANAGE"));

        assertThat(get("/api/v1/admin/roles/ADMIN/permissions", accessToken).status).isEqualTo(401);

        String freshToken = (String) body(login()).get("accessToken");
        Response withoutReadPermission = get("/api/v1/admin/roles/ADMIN/permissions", freshToken);
        // The ADMIN role no longer carries IDENTITY_ROLE_PERM_READ, but the bootstrapped
        // administrator still holds it through the SUPER_ADMIN permission group, so the
        // endpoint remains reachable; the role's own permission set reflects the change.
        assertThat(withoutReadPermission.status).isEqualTo(200);
        assertThat(withoutReadPermission.body).contains("IDENTITY_STAFF_CREATE");
        assertThat(withoutReadPermission.body).doesNotContain("IDENTITY_ROLE_PERM_READ");
    }

    @Test
    @Order(5)
    void openApiDocumentListsTheAdminEndpoints() throws Exception {
        Response response = get("/v3/api-docs", null);

        assertThat(response.status).isEqualTo(200);
        assertThat(response.body).contains("/api/v1/admin/staff-users");
        assertThat(response.body).contains("/api/v1/admin/permissions");
        assertThat(response.body).contains("/api/v1/admin/roles/{roleCode}/permissions");
        assertThat(response.body).contains("/api/v1/auth/register");
        assertThat(response.body).contains("ErrorResponse");
        assertThat(response.body).contains("IDENTITY_ADMIN_LOCKOUT_PREVENTED");
    }

    @Test
    @Order(6)
    void openApiDocumentPreservesDetailedDescriptions() throws Exception {
        Response response = get("/v3/api-docs", null);

        assertThat(response.status).isEqualTo(200);
        assertThat(response.body)
                .contains("**PURPOSE:**")
                .contains("**IMPORTANT BUSINESS RULES:**")
                .contains("**AUTHORIZATION:**")
                .contains("Creates a new user account in PENDING_VERIFICATION status.")
                .contains("Requires ROLE_ADMIN at the gateway and IDENTITY_ROLE_PERM_READ in the identity service.")
                .contains("Account created in PENDING_VERIFICATION.")
                .contains("Email address.");
    }

    private boolean attemptBootstrap(CountDownLatch startGate, String email, String fullName) {
        try {
            startGate.await(10, TimeUnit.SECONDS);
            adminBootstrapService.bootstrap(new BootstrapAdminRequest(email, PASSWORD, fullName));
            return true;
        } catch (BootstrapException ex) {
            return false;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String adminEmail() {
        return jdbcTemplate.queryForObject(
                "SELECT u.email FROM user_accounts u "
                        + "JOIN user_roles ur ON ur.user_id = u.id "
                        + "JOIN roles r ON r.id = ur.role_id "
                        + "WHERE r.code = 'ADMIN'",
                String.class);
    }

    private Response login() throws Exception {
        return post("/api/v1/auth/login",
                Map.of("identifier", adminEmail(), "password", PASSWORD), null);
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

    private Response send(HttpRequest request) throws Exception {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> body(Response response) {
        return objectMapper.readValue(response.body, Map.class);
    }

    private int countOccurrences(String text, String value) {
        int count = 0;
        int index = text.indexOf(value);
        while (index >= 0) {
            count++;
            index = text.indexOf(value, index + value.length());
        }
        return count;
    }

    private record Response(int status, String body) {
    }
}
