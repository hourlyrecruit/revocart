-- ============================================================================
-- Module 01: Identity & Access Management - Core Identity Tables
-- ============================================================================

CREATE TABLE user_accounts (
    id                UUID PRIMARY KEY,
    email             VARCHAR(255) UNIQUE,
    phone             VARCHAR(20)  UNIQUE,
    password_hash     VARCHAR(255) NOT NULL,
    full_name         VARCHAR(150) NOT NULL,
    account_status    VARCHAR(32)  NOT NULL,
    is_internal_staff BOOLEAN      NOT NULL DEFAULT FALSE,
    token_version     INT          NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_user_contact_present CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT chk_user_account_status CHECK (
        account_status IN ('PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DEACTIVATED')
    )
);

CREATE INDEX idx_user_accounts_status ON user_accounts (account_status);

CREATE TABLE roles (
    id          UUID PRIMARY KEY,
    code        VARCHAR(32)  NOT NULL UNIQUE,
    description VARCHAR(255),
    CONSTRAINT chk_role_code CHECK (code IN ('ADMIN', 'BUYER', 'PARTNER'))
);

CREATE TABLE user_roles (
    user_id     UUID        NOT NULL REFERENCES user_accounts (id) ON DELETE CASCADE,
    role_id     UUID        NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    assigned_by UUID,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE permissions (
    id           UUID PRIMARY KEY,
    code         VARCHAR(100) NOT NULL UNIQUE,
    module_scope VARCHAR(32)  NOT NULL,
    description  VARCHAR(255)
);

CREATE TABLE role_permissions (
    role_id       UUID NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions (id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_permissions (
    id             UUID PRIMARY KEY,
    user_id        UUID        NOT NULL REFERENCES user_accounts (id) ON DELETE CASCADE,
    permission_id  UUID        NOT NULL REFERENCES permissions (id) ON DELETE CASCADE,
    location_scope UUID,
    assigned_by    UUID,
    assigned_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_user_perm_global
    ON user_permissions (user_id, permission_id)
    WHERE location_scope IS NULL;

CREATE UNIQUE INDEX uq_user_perm_scoped
    ON user_permissions (user_id, permission_id, location_scope)
    WHERE location_scope IS NOT NULL;

CREATE INDEX idx_user_permissions_user_id ON user_permissions (user_id);
