-- ============================================================================
-- Module 01: Identity & Access Management - Sessions, OTP, Audit & Outbox
-- ============================================================================

CREATE TABLE refresh_sessions (
    id          UUID PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES user_accounts (id) ON DELETE CASCADE,
    token_hash  VARCHAR(255) NOT NULL UNIQUE,
    family_id   UUID         NOT NULL,
    revoked     BOOLEAN      NOT NULL DEFAULT FALSE,
    device_info VARCHAR(255),
    expires_at  TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    revoked_at  TIMESTAMPTZ
);

CREATE INDEX idx_refresh_sessions_user_id ON refresh_sessions (user_id);
CREATE INDEX idx_refresh_sessions_family_id ON refresh_sessions (family_id);

CREATE TABLE otp_challenges (
    id          UUID PRIMARY KEY,
    user_id     UUID         REFERENCES user_accounts (id) ON DELETE CASCADE,
    target      VARCHAR(255) NOT NULL,
    channel     VARCHAR(16)  NOT NULL,
    purpose     VARCHAR(32)  NOT NULL,
    otp_hash    VARCHAR(255) NOT NULL,
    attempts    INT          NOT NULL DEFAULT 0,
    verified    BOOLEAN      NOT NULL DEFAULT FALSE,
    expires_at  TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_otp_channel CHECK (channel IN ('EMAIL', 'SMS')),
    CONSTRAINT chk_otp_purpose CHECK (purpose IN ('REGISTRATION', 'LOGIN', 'PASSWORD_RESET'))
);

CREATE INDEX idx_otp_challenges_target_purpose ON otp_challenges (target, purpose, created_at DESC);

CREATE TABLE identity_audit_logs (
    id             UUID PRIMARY KEY,
    actor_id       UUID,
    target_user_id UUID,
    action         VARCHAR(64) NOT NULL,
    metadata       JSONB,
    correlation_id VARCHAR(64),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_identity_audit_target ON identity_audit_logs (target_user_id, created_at DESC);

CREATE TABLE outbox_events (
    id           UUID PRIMARY KEY,
    aggregate_id VARCHAR(64)  NOT NULL,
    event_type   VARCHAR(100) NOT NULL,
    topic        VARCHAR(150) NOT NULL,
    payload      TEXT         NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    retry_count  INT          NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ,
    CONSTRAINT chk_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED'))
);

CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);

CREATE TABLE processed_events (
    event_id       UUID         NOT NULL,
    consumer_group VARCHAR(100) NOT NULL,
    processed_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    PRIMARY KEY (event_id, consumer_group)
);
