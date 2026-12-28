package com.revocart.identity;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.AdminBootstrapService;
import com.revocart.identity.service.AdminIdentityService;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.RolePermissionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
class AdminLockoutIT {

    private static final String PASSWORD = "LockoutPass!123";
    private static final String SUPER_ADMIN_EMAIL = "lockout-super@example.com";
    private static final String ADMIN_A_EMAIL = "lockout-admin-a@example.com";
    private static final String ADMIN_B_EMAIL = "lockout-admin-b@example.com";
    private static final String MANAGE = "IDENTITY_ROLE_PERM_MANAGE";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AdminBootstrapService adminBootstrapService;

    @Autowired
    private AdminIdentityService adminIdentityService;

    @Autowired
    private RolePermissionService rolePermissionService;

    @Autowired
    private PermissionGroupService permissionGroupService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID superAdminId;
    private UUID adminAId;
    private UUID adminBId;
    private UUID adminRoleId;

    @BeforeEach
    void resetBaseline() {
        adminRoleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE code = 'ADMIN'", UUID.class);

        permissionGroupService.ensureSuperAdminGroup();
        superAdminId = ensureAdministrator(SUPER_ADMIN_EMAIL, "Lockout Super Admin", true);
        adminAId = ensureAdministrator(ADMIN_A_EMAIL, "Lockout Admin A", false);
        adminBId = ensureAdministrator(ADMIN_B_EMAIL, "Lockout Admin B", false);

        // Keep the ordinary administrators non-super while retaining the bootstrap super admin.
        jdbcTemplate.update("DELETE FROM user_permission_groups WHERE user_id IN (?, ?)", adminAId, adminBId);
        jdbcTemplate.update("DELETE FROM user_permissions WHERE user_id IN (?, ?)", adminAId, adminBId);

        UUID superGroupId = jdbcTemplate.queryForObject(
                "SELECT id FROM permission_groups WHERE code = 'SUPER_ADMIN'", UUID.class);
        jdbcTemplate.update(
                "INSERT INTO user_permission_groups (user_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                superAdminId, superGroupId);

        jdbcTemplate.update("DELETE FROM role_permissions WHERE role_id = ?", adminRoleId);
        jdbcTemplate.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT ?, p.id FROM permissions p WHERE p.code = ?
                ON CONFLICT (role_id, permission_id) DO NOTHING
                """, adminRoleId, MANAGE);
    }

    @Test
    void nonSuperAdminCannotModifyRolePermissions() {
        assertThatThrownBy(() -> rolePermissionService.replacePermissions(adminAId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE")))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void superAdminCanModifyRolePermissions() {
        var response = rolePermissionService.replacePermissions(superAdminId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE"));

        assertThat(response.permissions()).containsExactly("IDENTITY_STAFF_CREATE");
    }

    @Test
    void removalIsAllowedWhileAnotherAdministratorRetainsThePermission() {
        grantDirectManageToAdminB();

        var response = rolePermissionService.replacePermissions(superAdminId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE"));

        assertThat(response.permissions()).containsExactly("IDENTITY_STAFF_CREATE");
        assertThat(activeManagers()).isEqualTo(2);
    }

    @Test
    void nonSuperAdminCannotAssignAdminRoleDuringUserPermissionUpdate() {
        assertThatThrownBy(() -> adminIdentityService.updateUserPermissions(adminAId, adminBId,
                new UpdateUserPermissionsRequest(List.of(PublicRole.ADMIN), List.of())))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void permissionGroupGrantSatisfiesLockoutGuard() {
        removeManageFromAdminRole();
        UUID groupId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO permission_groups (id, code, name) VALUES (?, ?, ?)",
                groupId, "LOCKOUT_GRP_" + groupId.toString().substring(0, 8), "Lockout guard test group");
        jdbcTemplate.update(
                "INSERT INTO group_permissions (group_id, permission_id) "
                        + "SELECT ?, p.id FROM permissions p WHERE p.code = ?",
                groupId, MANAGE);
        jdbcTemplate.update(
                "INSERT INTO user_permission_groups (user_id, group_id) VALUES (?, ?)", adminAId, groupId);

        assertThat(activeManagers()).isEqualTo(2);

        var response = rolePermissionService.replacePermissions(superAdminId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE"));

        assertThat(response.permissions()).containsExactly("IDENTITY_STAFF_CREATE");
        assertThat(activeManagers()).isEqualTo(2);
    }

    @Test
    void lastSuperAdminCannotBeRemovedFromGroup() {
        UUID groupId = jdbcTemplate.queryForObject(
                "SELECT id FROM permission_groups WHERE code = 'SUPER_ADMIN'", UUID.class);

        assertThatThrownBy(() -> permissionGroupService.removeGroupFromUser(superAdminId, groupId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("last Super Admin");
    }

    private UUID ensureAdministrator(String email, String fullName, boolean bootstrap) {
        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_accounts WHERE email = ?", Integer.class, email);
        if (existing == 0) {
            if (bootstrap) {
                adminBootstrapService.bootstrap(new BootstrapAdminRequest(email, PASSWORD, fullName));
            } else {
                UUID id = UUID.randomUUID();
                jdbcTemplate.update("""
                        INSERT INTO user_accounts
                            (id, email, password_hash, full_name, account_status, is_internal_staff, token_version)
                        VALUES (?, ?, ?, ?, 'ACTIVE', true, 0)
                        """, id, email, passwordEncoder.encode(PASSWORD), fullName);
                jdbcTemplate.update("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)",
                        id, adminRoleId);
            }
        }
        return jdbcTemplate.queryForObject("SELECT id FROM user_accounts WHERE email = ?", UUID.class, email);
    }

    private void grantDirectManageToAdminB() {
        jdbcTemplate.update("""
                INSERT INTO user_permissions (id, user_id, permission_id)
                SELECT ?, ?, p.id FROM permissions p WHERE p.code = ?
                """, UUID.randomUUID(), adminBId, MANAGE);
    }

    private void removeManageFromAdminRole() {
        jdbcTemplate.update("""
                DELETE FROM role_permissions rp
                USING permissions p
                WHERE rp.permission_id = p.id AND rp.role_id = ? AND p.code = ?
                """, adminRoleId, MANAGE);
    }

    private int activeManagers() {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(DISTINCT u.id)
                FROM user_accounts u
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'ADMIN'
                  AND u.account_status = 'ACTIVE'
                  AND (u.id IN (SELECT up.user_id
                                FROM user_permissions up
                                JOIN permissions p ON p.id = up.permission_id
                                WHERE p.code = ?)
                       OR u.id IN (SELECT ur2.user_id
                                   FROM user_roles ur2
                                   JOIN role_permissions rp ON rp.role_id = ur2.role_id
                                   JOIN permissions p2 ON p2.id = rp.permission_id
                                   WHERE p2.code = ?)
                       OR u.id IN (SELECT upg.user_id
                                   FROM user_permission_groups upg
                                   JOIN group_permissions gp ON gp.group_id = upg.group_id
                                   JOIN permissions p3 ON p3.id = gp.permission_id
                                   WHERE p3.code = ?))
                """, Integer.class, MANAGE, MANAGE, MANAGE);
        return count == null ? 0 : count;
    }
}