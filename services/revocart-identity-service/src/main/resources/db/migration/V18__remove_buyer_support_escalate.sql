-- Explicitly ensure buyers never hold SUPPORT_ESCALATE through role, direct, or group grants.
-- Buyers must use the regular buyer support endpoints instead.

DELETE FROM role_permissions
WHERE permission_id IN (SELECT id FROM permissions WHERE code = 'SUPPORT_ESCALATE')
  AND role_id IN (SELECT id FROM roles WHERE code = 'BUYER');

DELETE FROM user_permissions
WHERE permission_id IN (SELECT id FROM permissions WHERE code = 'SUPPORT_ESCALATE')
  AND user_id IN (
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

DELETE FROM group_permissions
WHERE permission_id IN (SELECT id FROM permissions WHERE code = 'SUPPORT_ESCALATE')
  AND group_id IN (
      SELECT upg.group_id
      FROM user_permission_groups upg
      WHERE upg.user_id IN (
          SELECT ur.user_id
          FROM user_roles ur
          JOIN roles r ON r.id = ur.role_id
          WHERE r.code = 'BUYER'
      )
      AND upg.user_id NOT IN (
          SELECT ur.user_id
          FROM user_roles ur
          JOIN roles r ON r.id = ur.role_id
          WHERE r.code = 'ADMIN'
      )
  );
