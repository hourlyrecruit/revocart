-- Module 08 (customer used-mobile acquisition ownership): selling requests,
-- lifecycle history, communication, protected attachment metadata and audit logs.
-- Customer-visible timeline descriptions are stored separately from internal notes.

CREATE TABLE selling_requests (
    id                          UUID PRIMARY KEY,
    request_reference           VARCHAR(40)    NOT NULL UNIQUE,
    customer_id                 UUID           NOT NULL,
    status                      VARCHAR(40)    NOT NULL,
    device_category             VARCHAR(50)    NOT NULL,
    brand                       VARCHAR(100)   NOT NULL,
    model                       VARCHAR(120)   NOT NULL,
    variant                     VARCHAR(100),
    storage                     VARCHAR(50),
    purchase_year               INT,
    imei_serial                 VARCHAR(80),
    condition_checklist         JSONB          NOT NULL DEFAULT '{}'::jsonb,
    accessories                 TEXT,
    customer_notes              TEXT,
    visit_type                  VARCHAR(20)    NOT NULL CHECK (visit_type IN ('HOME_VISIT', 'STORE_VISIT')),
    preferred_store_id          UUID,
    preferred_date              DATE           NOT NULL,
    preferred_start             TIMESTAMPTZ    NOT NULL,
    preferred_end               TIMESTAMPTZ,
    address_line1               VARCHAR(255),
    address_line2               VARCHAR(255),
    city                        VARCHAR(100),
    state                       VARCHAR(100),
    pincode                     VARCHAR(20),
    customer_name               VARCHAR(150)   NOT NULL,
    customer_phone              VARCHAR(30)    NOT NULL,
    customer_email              VARCHAR(255),
    customer_visible_message    TEXT,
    internal_notes              TEXT,
    offer_amount                NUMERIC(12, 2) CHECK (offer_amount IS NULL OR offer_amount >= 0),
    offer_currency              VARCHAR(3)     NOT NULL DEFAULT 'INR',
    offer_notes                 TEXT,
    offer_made_at               TIMESTAMPTZ,
    offer_made_by               UUID,
    offer_version               INT            NOT NULL DEFAULT 0,
    customer_decision           VARCHAR(20)    CHECK (customer_decision IS NULL OR customer_decision IN ('ACCEPTED', 'DECLINED')),
    customer_decision_at        TIMESTAMPTZ,
    customer_decision_note      TEXT,
    inspection_started_at       TIMESTAMPTZ,
    inspection_completed_at     TIMESTAMPTZ,
    inspected_by                UUID,
    inspection_result           VARCHAR(20),
    inspection_findings         TEXT,
    inspection_tests            JSONB,
    inspection_photos           JSONB,
    collected_by                UUID,
    collected_at                TIMESTAMPTZ,
    collection_receipt          VARCHAR(80),
    rejection_reason            TEXT,
    cancellation_reason         TEXT,
    created_at                  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_selling_request_store CHECK (visit_type <> 'STORE_VISIT' OR preferred_store_id IS NOT NULL)
);

CREATE INDEX idx_selling_requests_customer ON selling_requests (customer_id, created_at DESC);
CREATE INDEX idx_selling_requests_status ON selling_requests (status, created_at DESC);
CREATE INDEX idx_selling_requests_visit_type ON selling_requests (visit_type, preferred_date);
CREATE INDEX idx_selling_requests_preferred_start ON selling_requests (preferred_start);

CREATE TABLE selling_request_status_history (
    id                           UUID PRIMARY KEY,
    request_id                   UUID         NOT NULL REFERENCES selling_requests (id) ON DELETE CASCADE,
    from_status                  VARCHAR(40),
    to_status                    VARCHAR(40)  NOT NULL,
    customer_visible_description TEXT         NOT NULL,
    internal_note                TEXT,
    actor_id                     UUID,
    actor_role                   VARCHAR(20)  NOT NULL,
    occurred_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_selling_history_request ON selling_request_status_history (request_id, occurred_at ASC);

CREATE TABLE selling_request_messages (
    id          UUID PRIMARY KEY,
    request_id  UUID         NOT NULL REFERENCES selling_requests (id) ON DELETE CASCADE,
    author_id   UUID,
    author_role VARCHAR(20)  NOT NULL,
    visibility  VARCHAR(20)  NOT NULL CHECK (visibility IN ('CUSTOMER', 'INTERNAL')),
    message     TEXT         NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_selling_messages_request ON selling_request_messages (request_id, created_at ASC);

CREATE TABLE selling_request_attachments (
    id                UUID PRIMARY KEY,
    request_id        UUID         NOT NULL REFERENCES selling_requests (id) ON DELETE CASCADE,
    uploaded_by       UUID         NOT NULL,
    uploaded_by_role  VARCHAR(20)  NOT NULL,
    attachment_type   VARCHAR(20)  NOT NULL CHECK (attachment_type IN ('IMAGE', 'DOCUMENT')),
    original_filename VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    size_bytes        BIGINT       NOT NULL CHECK (size_bytes > 0),
    storage_key       VARCHAR(255) NOT NULL UNIQUE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_selling_attachments_request ON selling_request_attachments (request_id, created_at ASC);

CREATE TABLE selling_request_audit_logs (
    id          UUID PRIMARY KEY,
    request_id  UUID         NOT NULL REFERENCES selling_requests (id) ON DELETE CASCADE,
    action      VARCHAR(60)  NOT NULL,
    actor_id    UUID,
    actor_role  VARCHAR(20)  NOT NULL,
    details     TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_selling_audit_request ON selling_request_audit_logs (request_id, created_at ASC);
