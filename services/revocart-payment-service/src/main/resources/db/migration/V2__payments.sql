-- Module 07: Purchase payments and customer used-mobile selling payments.
-- Kept as separate tables so purchase payment history and selling payment history never mix.

CREATE TABLE purchase_payments (
    id                UUID PRIMARY KEY,
    payment_reference VARCHAR(40)    NOT NULL UNIQUE,
    order_id          UUID           NOT NULL,
    order_number      VARCHAR(40)    NOT NULL,
    user_id           UUID           NOT NULL,
    amount            NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    currency          VARCHAR(3)     NOT NULL DEFAULT 'INR',
    method            VARCHAR(20)    NOT NULL,
    status            VARCHAR(20)    NOT NULL CHECK (status IN ('PROCESSING', 'SUCCESS', 'FAILED', 'REFUNDED')),
    gateway_reference VARCHAR(80),
    failure_reason    TEXT,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    completed_at      TIMESTAMPTZ
);

CREATE INDEX idx_purchase_payments_user ON purchase_payments (user_id, created_at DESC);
CREATE INDEX idx_purchase_payments_order ON purchase_payments (order_id);

CREATE TABLE selling_payments (
    id                       UUID PRIMARY KEY,
    payment_reference        VARCHAR(40)    NOT NULL UNIQUE,
    selling_request_id       UUID           NOT NULL,
    selling_request_reference VARCHAR(40),
    customer_id              UUID           NOT NULL,
    amount                   NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    currency                 VARCHAR(3)     NOT NULL DEFAULT 'INR',
    method                   VARCHAR(30)    NOT NULL,
    status                   VARCHAR(20)    NOT NULL CHECK (status IN ('COMPLETED', 'FAILED')),
    provider_reference       VARCHAR(100),
    failure_reason           TEXT,
    recorded_by              UUID,
    created_at               TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    completed_at             TIMESTAMPTZ
);

CREATE INDEX idx_selling_payments_customer ON selling_payments (customer_id, created_at DESC);
CREATE INDEX idx_selling_payments_request ON selling_payments (selling_request_id, created_at DESC);
