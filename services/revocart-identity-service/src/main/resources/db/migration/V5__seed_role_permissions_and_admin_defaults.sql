-- ============================================================================
-- Module 01: Role-Permission Mapping
-- Adds the two mapping-management permission codes and grants the ADMIN role
-- its default identity permissions. BUYER and PARTNER have no identity-scope
-- defaults (see module-01 documentation: open decision).
-- ============================================================================

INSERT INTO permissions (id, code, module_scope, description) VALUES
    ('20000000-0000-0000-0000-000000000039', 'IDENTITY_ROLE_PERM_READ', 'M01', 'Read role-permission mappings'),
    ('20000000-0000-0000-0000-000000000040', 'IDENTITY_ROLE_PERM_MANAGE', 'M01', 'Manage role-permission mappings')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000001', p.id
FROM permissions p
WHERE p.code IN (
    'IDENTITY_STAFF_CREATE',
    'IDENTITY_PERM_MANAGE',
    'IDENTITY_USER_STATUS',
    'IDENTITY_ROLE_PERM_READ',
    'IDENTITY_ROLE_PERM_MANAGE'
)
ON CONFLICT (role_id, permission_id) DO NOTHING;
