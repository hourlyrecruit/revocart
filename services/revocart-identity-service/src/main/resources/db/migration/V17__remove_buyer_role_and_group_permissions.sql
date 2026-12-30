-- Remove any remaining BUYER role permissions and buyer permission-group grants.
-- Bump token versions for buyer accounts so existing tokens lose stale permission claims.

UPDATE user_accounts
SET token_version = token_version + 1
WHERE id IN (
    SELECT ur.user_id
    FROM user_roles ur
    JOIN roles r ON r.id = ur.role_id
    WHERE r.code = 'BUYER'
)
AND id NOT IN (
    SELECT ur.user_id
    FROM user_roles ur
    JOIN roles r ON r.id = ur.role_id
    WHERE r.code = 'ADMIN'
);

DELETE FROM user_permission_groups
WHERE user_id IN (
    SELECT ur.user_id
    FROM user_roles ur
    JOIN roles r ON r.id = ur.role_id
    WHERE r.code = 'BUYER'
)
AND user_id NOT IN (
    SELECT ur.user_id
    FROM user_roles ur
    JOIN roles r ON r.id = ur.role_id
    WHERE r.code = 'ADMIN'
);

DELETE FROM role_permissions
WHERE role_id IN (SELECT id FROM roles WHERE code = 'BUYER');
