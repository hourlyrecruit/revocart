package com.revocart.identity.service;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

/**
 * Protects the platform from administrator lockout.
 *
 * <p>After a permission or role change is applied inside the current transaction, the guard
 * checks that at least one ACTIVE user with the ADMIN role still holds
 * {@code IDENTITY_ROLE_PERM_MANAGE}, either through role mappings, a direct grant, or a
 * permission group. When none is left, the caller throws and the transaction rolls back.</p>
 *
 * <p>A PostgreSQL advisory lock serialises permission-management writes so that two
 * concurrent requests cannot each rely on the other's permissions and remove both.</p>
 */
@Component
public class AdminLockoutGuard {

    static final String PERMISSION_MANAGE_CODE = "IDENTITY_ROLE_PERM_MANAGE";

    private static final long MANAGEMENT_LOCK_KEY = 524_356_002L;

    private final EntityManager entityManager;

    public AdminLockoutGuard(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Takes the transaction-scoped advisory lock. Call inside a transaction before changing
     * roles or permissions.
     */
    public void lockPermissionManagement() {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(:lockKey)")
                .setParameter("lockKey", MANAGEMENT_LOCK_KEY)
                .getSingleResult();
    }

    /**
     * Evaluates the effective permissions of every ACTIVE administrator and reports whether at
     * least one still holds {@code IDENTITY_ROLE_PERM_MANAGE}.
     */
    public boolean activeAdministratorCanManagePermissions() {
        Object result = entityManager.createNativeQuery("""
                        SELECT COUNT(DISTINCT u.id)
                        FROM user_accounts u
                        JOIN user_roles ur ON ur.user_id = u.id
                        JOIN roles r ON r.id = ur.role_id
                        WHERE r.code = 'ADMIN'
                          AND u.account_status = 'ACTIVE'
                          AND (
                            EXISTS (SELECT 1
                                    FROM user_permissions up
                                    JOIN permissions p ON p.id = up.permission_id
                                    WHERE up.user_id = u.id AND p.code = :code)
                            OR EXISTS (SELECT 1
                                       FROM user_roles ur2
                                       JOIN role_permissions rp ON rp.role_id = ur2.role_id
                                       JOIN permissions p2 ON p2.id = rp.permission_id
                                       WHERE ur2.user_id = u.id AND p2.code = :code)
                            OR EXISTS (SELECT 1
                                       FROM user_permission_groups upg
                                       JOIN group_permissions gp ON gp.group_id = upg.group_id
                                       JOIN permissions p3 ON p3.id = gp.permission_id
                                       WHERE upg.user_id = u.id AND p3.code = :code)
                          )
                        """)
                .setParameter("code", PERMISSION_MANAGE_CODE)
                .getSingleResult();

        return result instanceof Number count && count.longValue() > 0;
    }
}
