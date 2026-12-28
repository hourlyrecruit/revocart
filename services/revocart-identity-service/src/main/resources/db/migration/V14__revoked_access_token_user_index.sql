CREATE INDEX IF NOT EXISTS idx_revoked_access_tokens_user_id
    ON revoked_access_tokens (user_id);