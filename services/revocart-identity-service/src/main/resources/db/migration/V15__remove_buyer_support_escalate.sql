-- Buyers must not hold staff support permissions. Remove any direct BUYER -> SUPPORT_ESCALATE mapping.
DELETE FROM role_permissions
WHERE role_id IN (SELECT id FROM roles WHERE code = 'BUYER')
  AND permission_id IN (SELECT id FROM permissions WHERE code = 'SUPPORT_ESCALATE');
