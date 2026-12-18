-- Remove unused MFA (TOTP) data model.

DROP TABLE IF EXISTS recovery_codes;
DROP TABLE IF EXISTS user_mfa_secrets;

ALTER TABLE user_accounts
    DROP COLUMN IF EXISTS mfa_secret,
    DROP COLUMN IF EXISTS mfa_enabled;
