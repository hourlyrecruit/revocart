package com.revocart.identity;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.AdminBootstrapService;
import com.revocart.identity.service.AdminIdentityService;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID adminAId;
    private UUID adminBId;
    private UUID adminRoleId;

    @BeforeEach
    void resetBaseline() {
        adminRoleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE code = 'ADMIN'", UUID.class);

        adminAId = ensureAdministrator(ADMIN_A_EMAIL, "Lockout Admin A", true);
        adminBId = ensureAdministrator(ADMIN_B_EMAIL, "Lockout Admin B", false);

        jdbcTemplate.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT ?, p.id FROM permissions p WHERE p.code = ?
                ON CONFLICT (role_id, permission_id) DO NOTHING
                """, adminRoleId, MANAGE);
        jdbcTemplate.update("DELETE FROM user_permissions WHERE user_id = ?", adminBId);
        jdbcTemplate.update("DELETE FROM user_permission_groups WHERE user_id IN (?, ?)", adminAId, adminBId);
    }

    @Test
    void removalIsAllowedWhileAnotherAdministratorRetainsThePermission() {
        grantDirectManageToAdminB();

        var response = rolePermissionService.replacePermissions(adminAId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE"));

        assertThat(response.permissions()).containsExactly("IDENTITY_STAFF_CREATE");
        assertThat(activeManagers()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_permissions up JOIN permissions p ON p.id = up.permission_id "
                        + "WHERE up.user_id = ? AND p.code = ?", Integer.class, adminBId, MANAGE))
                .isEqualTo(1);
        assertThat(countAudit("ROLE_PERMISSIONS_UPDATED")).isPositive();
    }

    @Test
    void removalIsRejectedWhenItWouldLeaveNoAdministrator() {
        assertThatThrownBy(() -> rolePermissionService.replacePermissions(adminAId, PublicRole.ADMIN, List.of()))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_ADMIN_LOCKOUT_PREVENTED");
                });

        // Both administrators keep management through the restored role mapping.
        assertThat(activeManagers()).isEqualTo(2);
        assertThat(roleHasManage()).isTrue();
        assertThat(countAudit("ROLE_PERMISSIONS_UPDATE_REJECTED")).isPositive();
    }

    @Test
    void directGrantRemovalIsRejectedWhenTheRoleNoLongerGrantsManagement() {
        removeManageFromAdminRole();
        grantDirectManageToAdminB();

        assertThat(activeManagers()).isEqualTo(1);

        assertThatThrownBy(() -> adminIdentityService.updateUserPermissions(adminAId, adminBId,
                new UpdateUserPermissionsRequest(List.of(PublicRole.ADMIN), List.of())))
                .isInstanceOfSatisfying(IdentityException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("IDENTITY_ADMIN_LOCKOUT_PREVENTED"));

        assertThat(activeManagers()).isEqualTo(1);
        assertThat(countAudit("USER_PERMISSIONS_UPDATE_REJECTED")).isPositive();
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

        assertThat(activeManagers()).isEqualTo(1);

        var response = rolePermissionService.replacePermissions(adminAId, PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE"));

        assertThat(response.permissions()).containsExactly("IDENTITY_STAFF_CREATE");
        assertThat(activeManagers()).isEqualTo(1);
    }

    @Test
    void concurrentChangesCannotRemoveEveryManager() throws Exception {
        grantDirectManageToAdminB();
        assertThat(activeManagers()).isEqualTo(2);

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger lockoutRejections = new AtomicInteger();
        try {
            Future<?> removeRoleMapping = pool.submit(() -> {
                await(startGate);
                try {
                    rolePermissionService.replacePermissions(adminAId, PublicRole.ADMIN, List.of());
                    successes.incrementAndGet();
                } catch (IdentityException ex) {
                    if ("IDENTITY_ADMIN_LOCKOUT_PREVENTED".equals(ex.getCode())) {
                        lockoutRejections.incrementAndGet();
                    }
                }
                return null;
            });
            Future<?> removeDirectGrant = pool.submit(() -> {
                await(startGate);
                try {
                    adminIdentityService.updateUserPermissions(adminAId, adminBId,
                            new UpdateUserPermissionsRequest(List.of(PublicRole.ADMIN), List.of()));
                    successes.incrementAndGet();
                } catch (IdentityException ex) {
                    if ("IDENTITY_ADMIN_LOCKOUT_PREVENTED".equals(ex.getCode())) {
                        lockoutRejections.incrementAndGet();
                    }
                }
                return null;
            });

            startGate.countDown();
            removeRoleMapping.get(30, TimeUnit.SECONDS);
            removeDirectGrant.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(lockoutRejections.get()).isEqualTo(1);
        assertThat(activeManagers()).isGreaterThanOrEqualTo(1);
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

    private boolean roleHasManage() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_permissions rp JOIN permissions p ON p.id = rp.permission_id "
                        + "WHERE rp.role_id = ? AND p.code = ?",
                Integer.class, adminRoleId, MANAGE);
        return count != null && count > 0;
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

    private int countAudit(String action) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM identity_audit_logs WHERE action = ?", Integer.class, action);
        return count == null ? 0 : count;
    }

    private void await(CountDownLatch gate) {
        try {
            gate.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
