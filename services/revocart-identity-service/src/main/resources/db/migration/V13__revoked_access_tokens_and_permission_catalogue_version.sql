-- DB-backed fallback for revoked access-token JTIs and explicit permission catalogue version.

CREATE TABLE IF NOT EXISTS revoked_access_tokens (
    jti VARCHAR(255) PRIMARY KEY,
    user_id UUID REFERENCES user_accounts (id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_revoked_access_tokens_expires_at
    ON revoked_access_tokens (expires_at);

ALTER TABLE permission_groups
    ADD COLUMN IF NOT EXISTS catalogue_version VARCHAR(128);