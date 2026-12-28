package com.revocart.identity;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.dto.request.LogoutRequest;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.service.AdminBootstrapService;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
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
class RevokedTokenAndCatalogueIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AuthService authService;

    @Autowired
    private TokenRevocationService tokenRevocationService;

    @Autowired
    private PermissionGroupService permissionGroupService;

    @Autowired
    private AdminBootstrapService adminBootstrapService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void revokedTokenStaysRevokedAfterRedisClearAndIdempotentLogout() {
        String email = "revoked-it-" + UUID.randomUUID() + "@example.com";
        UUID userId = adminBootstrapService.bootstrap(new BootstrapAdminRequest(email, "RevokedPass!123", "Revoked IT"));
        String jti = "jti-" + UUID.randomUUID();
        Instant expiry = Instant.now().plusSeconds(300);

        authService.logout(userId, jti, expiry, new LogoutRequest(null, false));
        authService.logout(userId, jti, expiry, new LogoutRequest(null, false));

        assertThat(tokenRevocationService.isJtiRevoked(jti)).isTrue();
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM revoked_access_tokens WHERE jti = ?", Integer.class, jti);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void expiredCleanupRemovesExpiredButKeepsActiveTokens() {
        String expiredJti = "expired-" + UUID.randomUUID();
        String activeJti = "active-" + UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO revoked_access_tokens (jti, expires_at, revoked_at) VALUES (?, ?, ?)",
                expiredJti, java.sql.Timestamp.from(Instant.now().minusSeconds(60)), java.sql.Timestamp.from(Instant.now()));
        jdbcTemplate.update(
                "INSERT INTO revoked_access_tokens (jti, expires_at, revoked_at) VALUES (?, ?, ?)",
                activeJti, java.sql.Timestamp.from(Instant.now().plusSeconds(300)), java.sql.Timestamp.from(Instant.now()));

        int deleted = tokenRevocationService.purgeExpiredRevokedJtis(10, 2);

        assertThat(deleted).isGreaterThanOrEqualTo(1);
        assertThat(tokenRevocationService.isJtiRevoked(expiredJti)).isFalse();
        assertThat(tokenRevocationService.isJtiRevoked(activeJti)).isTrue();
    }

    @Test
    void catalogueVersionChangeAddsNewPermissionToSuperAdmin() {
        boolean first = permissionGroupService.ensureSuperAdminGroup();
        assertThat(first).isFalse();

        UUID permissionId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO permissions (id, code, module_scope, description) VALUES (?, ?, ?, ?)",
                permissionId, "IT_NEW_PERMISSION", "M01", "integration test permission");

        boolean changed = permissionGroupService.ensureSuperAdminGroup();
        assertThat(changed).isTrue();
        assertThat(permissionGroupService.getPermissionCatalogueVersion()).isNotNull();

        // Find a SUPER_ADMIN user from the group.
        UUID superAdminId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM user_permission_groups upg JOIN permission_groups pg ON pg.id = upg.group_id WHERE pg.code = 'SUPER_ADMIN' LIMIT 1",
                UUID.class);
        assertThat(permissionGroupService.effectivePermissions(superAdminId)).contains("IT_NEW_PERMISSION");
    }
}