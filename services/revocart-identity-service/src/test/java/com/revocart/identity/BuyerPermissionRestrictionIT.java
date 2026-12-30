package com.revocart.identity;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.service.AdminBootstrapService;
import com.revocart.identity.service.PermissionGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
class BuyerPermissionRestrictionIT {

    private static final String ADMIN_EMAIL = "buyer-perm-admin@example.com";
    private static final String ADMIN_PASSWORD = "BuyerAdminPass!123";
    private static final String BUYER_PASSWORD = "StrongPassword!123";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AdminBootstrapService adminBootstrapService;

    @Autowired
    private PermissionGroupService permissionGroupService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int port;

    private String adminToken;

    @BeforeEach
    void setUpAdmin() throws Exception {
        Integer admins = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.code = 'ADMIN'",
                Integer.class);
        if (admins == null || admins == 0) {
            adminBootstrapService.bootstrap(new BootstrapAdminRequest(ADMIN_EMAIL, ADMIN_PASSWORD, "Buyer Perm Admin"));
        }
        adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    @Test
    void adminApiCannotAssignPermissionGroupToBuyer() throws Exception {
        UUID buyerId = registerAndActivateBuyer(uniqueEmail("group"));
        String groupCode = "IT_BUYER_GROUP_" + UUID.randomUUID().toString().substring(0, 8);
        UUID groupId = permissionGroupService.createGroup(groupCode, "IT Buyer Group", "test group").id();

        Response response = post("/api/v1/admin/users/" + buyerId + "/permission-groups/" + groupId, null, adminToken);

        assertThat(response.status).isEqualTo(400);
        assertThat(response.body).contains("BUYER_PERMISSION_NOT_ALLOWED");
        Integer memberships = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_permission_groups WHERE user_id = ? AND group_id = ?",
                Integer.class, buyerId, groupId);
        assertThat(memberships).isZero();
    }

    @Test
    void buyerTokenHasNoStaffPermissionsAfterLoginEvenWithStaleGrants() throws Exception {
        String buyerEmail = uniqueEmail("token");
        UUID buyerId = registerAndActivateBuyer(buyerEmail);
        UUID groupId = permissionGroupService.createGroup(
                "IT_STALE_GROUP_" + UUID.randomUUID().toString().substring(0, 8),
                "IT Stale Group", "test group").id();

        // Simulate legacy grants that may remain in the database.
        jdbcTemplate.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT r.id, p.id FROM roles r, permissions p
                WHERE r.code = 'BUYER' AND p.code = 'SUPPORT_ESCALATE'
                ON CONFLICT DO NOTHING
                """);
        jdbcTemplate.update("""
                INSERT INTO user_permissions (id, user_id, permission_id)
                SELECT ?, ?, p.id FROM permissions p WHERE p.code = 'SUPPORT_ESCALATE'
                """, UUID.randomUUID(), buyerId);
        jdbcTemplate.update(
                "INSERT INTO group_permissions (group_id, permission_id) SELECT ?, id FROM permissions WHERE code = 'SUPPORT_ESCALATE'",
                groupId);
        jdbcTemplate.update("INSERT INTO user_permission_groups (user_id, group_id) VALUES (?, ?)", buyerId, groupId);

        String buyerToken = login(buyerEmail, BUYER_PASSWORD);

        assertThat(buyerToken).isNotBlank();
        String payload = new String(Base64.getUrlDecoder().decode(buyerToken.split("\\.")[1]),
                StandardCharsets.UTF_8);
        @SuppressWarnings("unchecked")
        Map<String, Object> claims = objectMapper.readValue(payload, Map.class);
        assertThat(claims.get("roles")).isEqualTo(List.of("BUYER"));
        assertThat(claims.get("permissions")).isEqualTo(List.of());
    }

    private UUID registerAndActivateBuyer(String email) throws Exception {
        Response register = post("/api/v1/auth/register", Map.of(
                "fullName", "Permission Buyer",
                "email", email,
                "password", BUYER_PASSWORD,
                "requestedRole", "BUYER"), null);
        assertThat(register.status).isEqualTo(201);

        userAccountRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            user.setAccountStatus(AccountStatus.ACTIVE);
            userAccountRepository.save(user);
        });
        return jdbcTemplate.queryForObject("SELECT id FROM user_accounts WHERE email = ?", UUID.class, email);
    }

    private String uniqueEmail(String prefix) {
        return "buyer-" + prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private String login(String email, String password) throws Exception {
        Response response = post("/api/v1/auth/login",
                Map.of("identifier", email, "password", password), null);
        assertThat(response.status).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = objectMapper.readValue(response.body, Map.class);
        return (String) body.get("accessToken");
    }

    private Response post(String path, Map<String, Object> payload, String bearerToken) throws Exception {
        String body = payload == null ? "" : objectMapper.writeValueAsString(payload);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body());
    }

    private record Response(int status, String body) {
    }
}
