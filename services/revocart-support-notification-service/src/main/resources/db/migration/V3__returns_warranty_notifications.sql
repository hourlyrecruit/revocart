-- Module 09: Returns, warranty policies/claims, notification templates/versions/preferences/delivery logs.

CREATE TABLE return_policies (
    id                      UUID PRIMARY KEY,
    category_id             UUID           NOT NULL,
    version                 INT            NOT NULL CHECK (version > 0),
    effective_from          DATE           NOT NULL,
    effective_to            DATE,
    return_window_days      INT            NOT NULL CHECK (return_window_days > 0),
    full_refund_allowed     BOOLEAN        NOT NULL DEFAULT TRUE,
    partial_refund_allowed  BOOLEAN        NOT NULL DEFAULT TRUE,
    restocking_fee_percent  NUMERIC(5, 2)  NOT NULL DEFAULT 0 CHECK (restocking_fee_percent >= 0 AND restocking_fee_percent <= 100),
    policy_text             TEXT           NOT NULL,
    active                  BOOLEAN        NOT NULL DEFAULT TRUE,
    created_by              UUID,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_return_policy_version UNIQUE (category_id, version),
    CONSTRAINT chk_return_policy_effective CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE INDEX idx_return_policies_category_effective ON return_policies (category_id, effective_from DESC);

CREATE TABLE returns (
    id                  UUID PRIMARY KEY,
    return_reference    VARCHAR(40)  NOT NULL UNIQUE,
    order_id            UUID         NOT NULL,
    order_number        VARCHAR(40)  NOT NULL,
    user_id             UUID         NOT NULL,
    status              VARCHAR(30)  NOT NULL CHECK (status IN (
                            'REQUESTED', 'PICKUP_SCHEDULED', 'INSPECTION_PENDING', 'INSPECTION_PASSED',
                            'INSPECTION_FAILED', 'NEEDS_FURTHER_REVIEW', 'APPROVED', 'REJECTED',
                            'REFUND_PROCESSING', 'REFUNDED', 'COMPLETED', 'CANCELLED')),
    return_method       VARCHAR(20)  NOT NULL CHECK (return_method IN ('STORE_HANDOVER', 'HOME_PICKUP')),
    pickup_address      TEXT,
    pickup_scheduled_at TIMESTAMPTZ,
    reason              TEXT         NOT NULL,
    policy_id           UUID         REFERENCES return_policies (id),
    policy_version      INT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_returns_user ON returns (user_id, created_at DESC);
CREATE INDEX idx_returns_order ON returns (order_id);

CREATE TABLE return_items (
    id                  UUID PRIMARY KEY,
    return_id           UUID           NOT NULL REFERENCES returns (id) ON DELETE CASCADE,
    order_item_id       UUID           NOT NULL,
    product_id          UUID           NOT NULL,
    category_id         UUID           NOT NULL,
    quantity            INT            NOT NULL CHECK (quantity > 0),
    order_quantity      INT            NOT NULL CHECK (order_quantity > 0),
    line_total          NUMERIC(12, 2) NOT NULL CHECK (line_total >= 0),
    policy_id           UUID           NOT NULL REFERENCES return_policies (id),
    policy_version      INT            NOT NULL,
    inspection_result   VARCHAR(30),
    inspection_note     TEXT,
    refund_amount       NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (refund_amount >= 0)
);

CREATE INDEX idx_return_items_return ON return_items (return_id);

CREATE TABLE return_inspections (
    id              UUID PRIMARY KEY,
    return_id       UUID        NOT NULL REFERENCES returns (id) ON DELETE CASCADE,
    inspector_id    UUID,
    outcome         VARCHAR(30) NOT NULL CHECK (outcome IN ('PASSED', 'FAILED', 'NEEDS_FURTHER_REVIEW')),
    notes           TEXT,
    inspected_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_return_inspections_return ON return_inspections (return_id, inspected_at DESC);

CREATE TABLE return_refunds (
    id                  UUID PRIMARY KEY,
    return_id           UUID           NOT NULL UNIQUE REFERENCES returns (id),
    payment_id          UUID,
    refund_id           UUID,
    refund_reference    VARCHAR(80),
    amount              NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    status              VARCHAR(20)    NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    failure_reason      TEXT,
    requested_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ
);

CREATE TABLE warranty_policies (
    id              UUID PRIMARY KEY,
    category_id     UUID        NOT NULL,
    version         INT         NOT NULL CHECK (version > 0),
    effective_from  DATE        NOT NULL,
    effective_to    DATE,
    warranty_months INT         NOT NULL CHECK (warranty_months > 0),
    policy_text     TEXT        NOT NULL,
    active          BOOLEAN     NOT NULL DEFAULT TRUE,
    created_by      UUID,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_warranty_policy_version UNIQUE (category_id, version),
    CONSTRAINT chk_warranty_policy_effective CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE INDEX idx_warranty_policies_category_effective ON warranty_policies (category_id, effective_from DESC);

CREATE TABLE warranty_entitlements (
    id              UUID PRIMARY KEY,
    order_id        UUID         NOT NULL,
    order_item_id   UUID         NOT NULL UNIQUE,
    user_id         UUID         NOT NULL,
    product_id      UUID         NOT NULL,
    category_id     UUID         NOT NULL,
    policy_id       UUID         NOT NULL REFERENCES warranty_policies (id),
    policy_version  INT          NOT NULL,
    purchase_date   DATE         NOT NULL,
    starts_at       DATE         NOT NULL,
    expires_at      DATE         NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_warranty_entitlements_user ON warranty_entitlements (user_id, expires_at DESC);

CREATE TABLE warranty_claims (
    id                           UUID PRIMARY KEY,
    claim_reference              VARCHAR(40)  NOT NULL UNIQUE,
    entitlement_id               UUID         NOT NULL REFERENCES warranty_entitlements (id),
    user_id                      UUID         NOT NULL,
    issue_description            TEXT         NOT NULL,
    status                       VARCHAR(30)  NOT NULL CHECK (status IN (
                                     'SUBMITTED', 'UNDER_REVIEW', 'INSPECTION_SCHEDULED', 'INSPECTED',
                                     'APPROVED', 'REJECTED', 'REPAIR_IN_PROGRESS', 'REPLACED', 'REFUNDED', 'CLOSED', 'CANCELLED')),
    resolution                   VARCHAR(30)  CHECK (resolution IS NULL OR resolution IN ('REPAIR', 'REPLACEMENT', 'REFUND', 'REJECTION')),
    resolution_notes             TEXT,
    inspection_outcome           VARCHAR(30)  CHECK (inspection_outcome IS NULL OR inspection_outcome IN ('PASSED', 'FAILED', 'NEEDS_FURTHER_REVIEW')),
    inspection_notes             TEXT,
    additional_charge_required   BOOLEAN      NOT NULL DEFAULT FALSE,
    additional_charge_amount     NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (additional_charge_amount >= 0),
    additional_charge_status     VARCHAR(20)  NOT NULL DEFAULT 'NOT_REQUIRED'
                                 CHECK (additional_charge_status IN ('NOT_REQUIRED', 'PENDING', 'PAID', 'WAIVED')),
    refund_amount                NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (refund_amount >= 0),
    cost_amount                  NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (cost_amount >= 0),
    cost_notes                   TEXT,
    created_at                   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at                   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    closed_at                    TIMESTAMPTZ,
    CONSTRAINT chk_warranty_additional_charge CHECK (
        additional_charge_required = FALSE OR resolution = 'REJECTION')
);

CREATE INDEX idx_warranty_claims_user ON warranty_claims (user_id, created_at DESC);
CREATE INDEX idx_warranty_claims_status ON warranty_claims (status, created_at DESC);

CREATE TABLE warranty_claim_events (
    id           UUID PRIMARY KEY,
    claim_id     UUID        NOT NULL REFERENCES warranty_claims (id) ON DELETE CASCADE,
    event_type   VARCHAR(60) NOT NULL,
    notes        TEXT,
    actor_id     UUID,
    actor_role   VARCHAR(20) NOT NULL,
    occurred_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_warranty_claim_events_claim ON warranty_claim_events (claim_id, occurred_at ASC);

CREATE TABLE warranty_appointments (
    id              UUID PRIMARY KEY,
    claim_id        UUID        NOT NULL REFERENCES warranty_claims (id) ON DELETE CASCADE,
    mode            VARCHAR(30) NOT NULL CHECK (mode IN ('HOME_COURIER_PICKUP', 'STORE_HANDOVER', 'INSPECTION')),
    scheduled_at    TIMESTAMPTZ NOT NULL,
    store_id        UUID,
    pickup_address  TEXT,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED', 'RESCHEDULED')),
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_warranty_appointments_claim ON warranty_appointments (claim_id, scheduled_at DESC);

CREATE TABLE notification_templates (
    id               UUID PRIMARY KEY,
    template_key     VARCHAR(100) NOT NULL,
    name             VARCHAR(150) NOT NULL,
    channel          VARCHAR(20)  NOT NULL CHECK (channel IN ('EMAIL', 'SMS', 'IN_APP')),
    event_category   VARCHAR(60)  NOT NULL,
    subject_template TEXT,
    body_template    TEXT         NOT NULL,
    critical         BOOLEAN      NOT NULL DEFAULT FALSE,
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    current_version  INT          NOT NULL DEFAULT 1,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_template UNIQUE (template_key, channel)
);

CREATE TABLE notification_template_versions (
    id               UUID PRIMARY KEY,
    template_id      UUID        NOT NULL REFERENCES notification_templates (id) ON DELETE CASCADE,
    version          INT         NOT NULL,
    subject_template TEXT,
    body_template    TEXT        NOT NULL,
    change_note      TEXT,
    created_by       UUID,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_template_version UNIQUE (template_id, version)
);

CREATE TABLE notification_template_audit (
    id           UUID PRIMARY KEY,
    template_id  UUID        NOT NULL,
    action       VARCHAR(40) NOT NULL,
    version      INT,
    actor_id     UUID,
    details      TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notification_preferences (
    id              UUID PRIMARY KEY,
    principal_id    UUID        NOT NULL,
    principal_type  VARCHAR(20) NOT NULL CHECK (principal_type IN ('BUYER', 'ADMIN')),
    event_category  VARCHAR(60) NOT NULL,
    channel         VARCHAR(20) NOT NULL CHECK (channel IN ('EMAIL', 'SMS', 'IN_APP')),
    enabled         BOOLEAN     NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_preference UNIQUE (principal_id, principal_type, event_category, channel)
);

CREATE TABLE notification_admin_recipients (
    id              UUID PRIMARY KEY,
    admin_id        UUID        NOT NULL,
    event_category  VARCHAR(60) NOT NULL,
    email           VARCHAR(255),
    mobile          VARCHAR(30),
    active          BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_admin_notification_recipient UNIQUE (admin_id, event_category)
);

CREATE TABLE notification_deliveries (
    id                      UUID PRIMARY KEY,
    delivery_reference      VARCHAR(50)  NOT NULL UNIQUE,
    template_key            VARCHAR(100),
    event_category          VARCHAR(60)  NOT NULL,
    notification_type       VARCHAR(60)  NOT NULL,
    critical                BOOLEAN      NOT NULL DEFAULT FALSE,
    user_id                 UUID,
    recipient_address       VARCHAR(255),
    channel                 VARCHAR(20)  NOT NULL CHECK (channel IN ('EMAIL', 'SMS', 'IN_APP')),
    subject                 TEXT,
    body                    TEXT         NOT NULL,
    status                  VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'RETRY_SCHEDULED', 'SENT', 'FAILED', 'ESCALATED')),
    attempt_count           INT          NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_retries             INT          NOT NULL DEFAULT 5 CHECK (max_retries >= 0),
    retry_interval_seconds  INT          NOT NULL DEFAULT 300 CHECK (retry_interval_seconds >= 0),
    next_retry_at           TIMESTAMPTZ,
    last_failure_reason     TEXT,
    escalation_level        INT          NOT NULL DEFAULT 0,
    escalated_at            TIMESTAMPTZ,
    dedupe_key              VARCHAR(150) UNIQUE,
    related_entity_type     VARCHAR(40),
    related_entity_id       UUID,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    sent_at                 TIMESTAMPTZ
);

CREATE INDEX idx_notification_deliveries_status ON notification_deliveries (status, next_retry_at);
CREATE INDEX idx_notification_deliveries_user ON notification_deliveries (user_id, created_at DESC);
