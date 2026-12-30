package com.revocart.identity;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Applies the migrations to a database at the pre-V5 schema, inserts representative data,
 * then runs V5 and checks that existing rows survive and the new mappings are created once.
 * A second database proves that a failing V5 rolls back completely and can be repaired.
 */
@Testcontainers(disabledWithoutDocker = true)
class FlywayUpgradeIT {

    private static final String MIGRATION_LOCATION = "classpath:db/migration";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Test
    void v5UpgradesAnExistingDatabaseWithoutDataLoss() throws Exception {
        migrate("test", "4");
        seedPreV5Data();

        int rolesBefore = count("test", "SELECT COUNT(*) FROM roles");
        int permissionsBefore = count("test", "SELECT COUNT(*) FROM permissions");
        int usersBefore = count("test", "SELECT COUNT(*) FROM user_accounts");
        int userRolesBefore = count("test", "SELECT COUNT(*) FROM user_roles");
        int userPermissionsBefore = count("test", "SELECT COUNT(*) FROM user_permissions");
        int rolePermissionsBefore = count("test", "SELECT COUNT(*) FROM role_permissions");

        migrate("test", null);

        assertThat(count("test", "SELECT COUNT(*) FROM roles")).isEqualTo(rolesBefore - 1);
        assertThat(count("test", "SELECT COUNT(*) FROM permissions")).isEqualTo(permissionsBefore + 4);
        assertThat(count("test", "SELECT COUNT(*) FROM user_accounts")).isEqualTo(usersBefore);
        assertThat(count("test", "SELECT COUNT(*) FROM user_roles")).isEqualTo(userRolesBefore);
        assertThat(count("test", "SELECT COUNT(*) FROM user_permissions")).isZero();
        assertThat(count("test", "SELECT COUNT(*) FROM role_permissions")).isEqualTo(42);

        assertThat(count("test",
                "SELECT COUNT(*) FROM permissions WHERE code = 'IDENTITY_ROLE_PERM_READ'")).isEqualTo(1);
        assertThat(count("test",
                "SELECT COUNT(*) FROM permissions WHERE code = 'IDENTITY_ROLE_PERM_MANAGE'")).isEqualTo(1);

        assertThat(adminRolePermissions()).containsExactly(
                "ANALYTICS_FINANCE_READ",
                "ANALYTICS_INVENTORY_READ",
                "ANALYTICS_REPAIR_READ",
                "ANALYTICS_SALES_READ",
                "ANALYTICS_SUPPORT_READ",
                "CATALOG_PUBLISH",
                "CATALOG_WRITE",
                "IDENTITY_OUTBOX_READ",
                "IDENTITY_OUTBOX_REPLAY",
                "IDENTITY_PERM_MANAGE",
                "IDENTITY_ROLE_PERM_MANAGE",
                "IDENTITY_ROLE_PERM_READ",
                "IDENTITY_STAFF_CREATE",
                "IDENTITY_USER_STATUS",
                "INVENTORY_ADJUST",
                "INVENTORY_TRANSFER",
                "ORDER_CANCEL",
                "ORDER_READ",
                "PARTNER_APPROVE",
                "PAYMENT_READ",
                "PAYMENT_RECONCILE",
                "PAYMENT_REFUND",
                "PAYOUT_EXECUTE",
                "PRICING_WRITE",
                "PROCUREMENT_CREATE",
                "PROMO_WRITE",
                "QUALITY_APPROVE",
                "REFURB_INTAKE",
                "REFURB_TECH",
                "REPAIR_ASSIGN",
                "REPAIR_DIAGNOSE",
                "REPAIR_QC",
                "REPORT_EXPORT",
                "REPORT_READ",
                "RETURN_APPROVE",
                "SEARCH_ADMIN",
                "STORE_MANAGE",
                "SUPPORT_ESCALATE",
                "SUPPORT_READ",
                "WAREHOUSE_RECEIVE",
                "WORKFORCE_MANAGE",
                "WORKFORCE_SCHEDULE"
        );

        assertThat(rolePermissions("BUYER")).isEmpty();
        assertThat(count("test", "SELECT COUNT(*) FROM roles WHERE code = 'PARTNER'")).isZero();
        assertThat(count("test", """
                SELECT COUNT(*)
                FROM user_roles ur
                JOIN roles r ON r.id = ur.role_id AND r.code = 'BUYER'
                JOIN user_accounts u ON u.id = ur.user_id
                WHERE u.email = 'existing-partner@example.com'
                """)).isEqualTo(1);

        assertThat(count("test",
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '5' AND success")).isEqualTo(1);
        assertThat(count("test",
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = false")).isZero();

        assertThat(count("test", "SELECT COUNT(*) FROM role_permissions rp "
                + "LEFT JOIN roles r ON r.id = rp.role_id "
                + "LEFT JOIN permissions p ON p.id = rp.permission_id "
                + "WHERE r.id IS NULL OR p.id IS NULL")).isZero();

        assertThatThrownBy(() -> execute("test",
                "INSERT INTO role_permissions (role_id, permission_id) VALUES (?, ?)",
                UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void buyerRoleGroupAndDirectGrantsAreRemovedByRestrictionMigrations() throws Exception {
        execute("test", "CREATE DATABASE buyer_restrictions");
        String database = "buyer_restrictions";
        migrate(database, "14");

        UUID buyerId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        execute(database, """
                INSERT INTO user_accounts
                    (id, email, password_hash, full_name, account_status, is_internal_staff, token_version)
                VALUES (?, 'restricted-buyer@example.com', 'stored-hash', 'Restricted Buyer', 'ACTIVE', false, 0)
                """, buyerId);
        execute(database, "INSERT INTO user_roles (user_id, role_id) "
                + "SELECT ?, id FROM roles WHERE code = 'BUYER'", buyerId);
        execute(database, """
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT r.id, p.id FROM roles r, permissions p
                WHERE r.code = 'BUYER' AND p.code = 'SUPPORT_ESCALATE'
                """);
        execute(database, """
                INSERT INTO user_permissions (id, user_id, permission_id)
                SELECT ?, ?, p.id FROM permissions p WHERE p.code = 'SUPPORT_ESCALATE'
                """, UUID.randomUUID(), buyerId);
        execute(database, """
                INSERT INTO permission_groups (id, code, name, description)
                VALUES (?, 'IT_BUYER_GROUP', 'IT Buyer Group', 'test group')
                """, groupId);
        execute(database, """
                INSERT INTO group_permissions (group_id, permission_id)
                SELECT ?, p.id FROM permissions p WHERE p.code = 'SUPPORT_ESCALATE'
                """, groupId);
        execute(database, "INSERT INTO user_permission_groups (user_id, group_id) VALUES (?, ?)",
                buyerId, groupId);

        migrate(database, null);

        assertThat(count(database, "SELECT COUNT(*) FROM role_permissions rp "
                + "JOIN roles r ON r.id = rp.role_id WHERE r.code = 'BUYER'")).isZero();
        assertThat(count(database, "SELECT COUNT(*) FROM user_permissions WHERE user_id = '" + buyerId + "'")).isZero();
        assertThat(count(database, "SELECT COUNT(*) FROM user_permission_groups WHERE user_id = '" + buyerId + "'")).isZero();
        assertThat(count(database, "SELECT token_version FROM user_accounts WHERE id = '" + buyerId + "'")).isGreaterThan(0);
    }

    @Test
    void failedMigrationLeavesNoPartialChangesAndCanBeRepaired() throws Exception {
        execute("test", "CREATE DATABASE upgrade_failure");
        String database = "upgrade_failure";
        migrate(database, "4");

        int permissionsBefore = count(database, "SELECT COUNT(*) FROM permissions");

        execute(database, """
                CREATE FUNCTION block_role_mapping() RETURNS trigger AS $$
                BEGIN
                    RAISE EXCEPTION 'simulated migration failure';
                END;
                $$ LANGUAGE plpgsql
                """);
        execute(database,
                "CREATE TRIGGER block_role_mapping BEFORE INSERT ON role_permissions "
                        + "FOR EACH ROW EXECUTE FUNCTION block_role_mapping()");

        assertThatThrownBy(() -> migrate(database, null)).isInstanceOf(FlywayException.class);

        assertThat(count(database, "SELECT COUNT(*) FROM permissions")).isEqualTo(permissionsBefore);
        assertThat(count(database,
                "SELECT COUNT(*) FROM permissions WHERE code IN "
                        + "('IDENTITY_ROLE_PERM_READ', 'IDENTITY_ROLE_PERM_MANAGE')")).isZero();
        assertThat(count(database, "SELECT COUNT(*) FROM role_permissions")).isZero();
        assertThat(count(database,
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '5' AND success")).isZero();
        assertThat(count(database,
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' AND success")).isEqualTo(1);

        execute(database, "DROP TRIGGER block_role_mapping ON role_permissions");
        execute(database, "DROP FUNCTION block_role_mapping()");
        Flyway.configure()
                .dataSource(url(database), postgres.getUsername(), postgres.getPassword())
                .locations(MIGRATION_LOCATION)
                .load()
                .repair();
        migrate(database, null);

        assertThat(count(database,
                "SELECT COUNT(*) FROM permissions WHERE code = 'IDENTITY_ROLE_PERM_READ'")).isEqualTo(1);
        assertThat(count(database, """
                SELECT COUNT(*)
                FROM role_permissions rp
                JOIN roles r ON r.id = rp.role_id
                WHERE r.code = 'ADMIN'
                """)).isEqualTo(42);
    }

    private void seedPreV5Data() throws Exception {
        UUID buyerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();

        execute("test", """
                INSERT INTO user_accounts
                    (id, email, password_hash, full_name, account_status, is_internal_staff, token_version)
                VALUES (?, 'existing-buyer@example.com', 'stored-hash', 'Existing Buyer', 'ACTIVE', false, 0)
                """, buyerId);
        execute("test", """
                INSERT INTO user_accounts
                    (id, email, password_hash, full_name, account_status, is_internal_staff, token_version)
                VALUES (?, 'existing-partner@example.com', 'stored-hash', 'Existing Partner', 'ACTIVE', false, 0)
                """, partnerId);
        execute("test", "INSERT INTO user_roles (user_id, role_id) "
                + "SELECT ?, id FROM roles WHERE code = 'BUYER'", buyerId);
        execute("test", "INSERT INTO user_roles (user_id, role_id) "
                + "SELECT ?, id FROM roles WHERE code = 'PARTNER'", partnerId);
        execute("test", """
                INSERT INTO user_permissions (id, user_id, permission_id)
                SELECT ?, ?, id FROM permissions WHERE code = 'ORDER_READ'
                """, UUID.randomUUID(), buyerId);
        execute("test", """
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT r.id, p.id FROM roles r, permissions p
                WHERE r.code = 'ADMIN' AND p.code = 'IDENTITY_STAFF_CREATE'
                """);
        execute("test", """
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT r.id, p.id FROM roles r, permissions p
                WHERE r.code = 'BUYER' AND p.code = 'ORDER_READ'
                """);
    }

    private void migrate(String database, String target) {
        var configuration = Flyway.configure()
                .dataSource(url(database), postgres.getUsername(), postgres.getPassword())
                .locations(MIGRATION_LOCATION);
        if (target != null) {
            configuration.target(MigrationVersion.fromVersion(target));
        }
        configuration.load().migrate();
    }

    private List<String> adminRolePermissions() throws Exception {
        return rolePermissions("ADMIN");
    }

    private List<String> rolePermissions(String roleCode) throws Exception {
        List<String> codes = new ArrayList<>();
        try (Connection connection = connection("test");
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("""
                     SELECT p.code
                     FROM role_permissions rp
                     JOIN roles r ON r.id = rp.role_id
                     JOIN permissions p ON p.id = rp.permission_id
                     WHERE r.code = '%s'
                     ORDER BY p.code
                     """.formatted(roleCode))) {
            while (rs.next()) {
                codes.add(rs.getString(1));
            }
        }
        return codes;
    }

    private int count(String database, String sql) throws Exception {
        try (Connection connection = connection(database);
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void execute(String database, String sql, Object... parameters) throws Exception {
        try (Connection connection = connection(database)) {
            if (parameters.length == 0) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute(sql);
                }
                return;
            }
            try (var prepared = connection.prepareStatement(sql)) {
                for (int i = 0; i < parameters.length; i++) {
                    prepared.setObject(i + 1, parameters[i]);
                }
                prepared.execute();
            }
        }
    }

    private Connection connection(String database) throws Exception {
        return DriverManager.getConnection(url(database), postgres.getUsername(), postgres.getPassword());
    }

    private String url(String database) {
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/" + database;
    }
}
