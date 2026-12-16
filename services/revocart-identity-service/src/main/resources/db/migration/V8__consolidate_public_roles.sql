-- Consolidate public application roles to ADMIN and BUYER only.
-- Existing legacy PARTNER assignments are migrated to BUYER before the role is removed so no
-- authentication data is lost. Supplier procurement is an external, offline process managed internally
-- by RevoCart ADMIN users through inventory stock entry; there is no supplier portal or supplier role.

INSERT INTO user_roles (user_id, role_id, assigned_by, assigned_at)
SELECT ur.user_id, b.id, ur.assigned_by, ur.assigned_at
FROM user_roles ur
JOIN roles p ON p.id = ur.role_id AND p.code = 'PARTNER'
JOIN roles b ON b.code = 'BUYER'
ON CONFLICT (user_id, role_id) DO NOTHING;

DELETE FROM user_roles
WHERE role_id IN (SELECT id FROM roles WHERE code = 'PARTNER');

DELETE FROM role_permissions
WHERE role_id IN (SELECT id FROM roles WHERE code = 'PARTNER');

DELETE FROM roles WHERE code = 'PARTNER';

ALTER TABLE roles DROP CONSTRAINT chk_role_code;
ALTER TABLE roles
    ADD CONSTRAINT chk_role_code CHECK (code IN ('ADMIN', 'BUYER'));

UPDATE roles
SET description = 'Customer purchasing products and selling used mobiles to RevoCart'
WHERE code = 'BUYER';
