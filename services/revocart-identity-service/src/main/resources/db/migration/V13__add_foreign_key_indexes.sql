-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_group_permissions_permission_id ON group_permissions (permission_id);
CREATE INDEX IF NOT EXISTS idx_otp_challenges_user_id ON otp_challenges (user_id);
CREATE INDEX IF NOT EXISTS idx_role_permissions_permission_id ON role_permissions (permission_id);
CREATE INDEX IF NOT EXISTS idx_user_permission_groups_group_id ON user_permission_groups (group_id);
CREATE INDEX IF NOT EXISTS idx_user_permissions_permission_id ON user_permissions (permission_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role_id ON user_roles (role_id);
