-- Remove any direct permission grants from buyer accounts (users with the BUYER role and no ADMIN role).
-- Also bump token versions so existing buyer tokens lose stale permission claims.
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
)
AND id IN (SELECT user_id FROM user_permissions);

DELETE FROM user_permissions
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
