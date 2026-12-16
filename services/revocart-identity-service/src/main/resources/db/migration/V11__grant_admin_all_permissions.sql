-- OD-05: ensure the ADMIN public role carries every defined permission code so that
-- cross-service @PreAuthorize hasAuthority(...) checks succeed for administrators.
-- Idempotent: only inserts missing (role, permission) pairs.

INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000001', p.id
FROM permissions p
WHERE NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = '10000000-0000-0000-0000-000000000001'
      AND rp.permission_id = p.id
)
ON CONFLICT (role_id, permission_id) DO NOTHING;