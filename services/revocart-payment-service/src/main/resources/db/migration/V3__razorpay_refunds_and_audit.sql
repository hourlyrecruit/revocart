-- Module 07: Real Razorpay integration, COD, refunds, idempotency, webhooks and immutable payment audit.

ALTER TABLE purchase_payments DROP CONSTRAINT IF EXISTS purchase_payments_status_check;
ALTER TABLE purchase_payments
    ADD CONSTRAINT purchase_payments_status_check
    CHECK (status IN ('PROCESSING', 'PAID_PENDING_CONFIRMATION', 'SUCCESS', 'FAILED', 'PENDING_COD',
                      'PARTIALLY_REFUNDED', 'REFUNDED'));

ALTER TABLE purchase_payments
    ADD COLUMN IF NOT EXISTS gateway_order_id VARCHAR(100),
    ADD COLUMN IF NOT EXISTS gateway_payment_id VARCHAR(100),
    ADD COLUMN IF NOT EXISTS gateway_signature VARCHAR(255),
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(120),
    ADD COLUMN IF NOT EXISTS paid_at TIMESTAMPTZ;

CREATE UNIQUE INDEX IF NOT EXISTS uq_purchase_payments_user_idempotency
    ON purchase_payments (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_purchase_payments_gateway_payment
    ON purchase_payments (gateway_payment_id) WHERE gateway_payment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_purchase_payments_gateway_order
    ON purchase_payments (gateway_order_id);

CREATE TABLE IF NOT EXISTS payment_refunds (
    id                  UUID PRIMARY KEY,
    refund_reference    VARCHAR(40)    NOT NULL UNIQUE,
    payment_id          UUID           NOT NULL REFERENCES purchase_payments (id),
    order_id            UUID           NOT NULL,
    user_id             UUID           NOT NULL,
    amount              NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    currency            VARCHAR(3)     NOT NULL DEFAULT 'INR',
    reason              TEXT,
    status              VARCHAR(20)    NOT NULL CHECK (status IN ('PROCESSING', 'COMPLETED', 'FAILED')),
    gateway_refund_id   VARCHAR(100),
    idempotency_key     VARCHAR(120),
    failure_reason      TEXT,
    created_by          UUID,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payment_refunds_idempotency
    ON payment_refunds (payment_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_payment_refunds_gateway_refund
    ON payment_refunds (gateway_refund_id) WHERE gateway_refund_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_payment_refunds_payment ON payment_refunds (payment_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payment_refunds_order ON payment_refunds (order_id, created_at DESC);

CREATE TABLE IF NOT EXISTS payment_webhook_events (
    id                  UUID PRIMARY KEY,
    provider            VARCHAR(30)    NOT NULL,
    event_id            VARCHAR(160)   NOT NULL,
    event_type          VARCHAR(100)   NOT NULL,
    payload             TEXT           NOT NULL,
    signature_verified  BOOLEAN        NOT NULL DEFAULT TRUE,
    processing_status   VARCHAR(20)    NOT NULL CHECK (processing_status IN ('PROCESSED', 'IGNORED', 'FAILED')),
    failure_reason      TEXT,
    received_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    processed_at        TIMESTAMPTZ,
    CONSTRAINT uq_payment_webhook_events UNIQUE (provider, event_id)
);

CREATE TABLE IF NOT EXISTS payment_audit_logs (
    id          UUID PRIMARY KEY,
    payment_id  UUID REFERENCES purchase_payments (id),
    refund_id   UUID REFERENCES payment_refunds (id),
    action      VARCHAR(80)  NOT NULL,
    actor_id    UUID,
    details     TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_payment_audit_payment ON payment_audit_logs (payment_id, created_at DESC);

CREATE OR REPLACE FUNCTION revocart_payment_audit_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Payment audit records are immutable.';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_payment_audit_immutable ON payment_audit_logs;
CREATE TRIGGER trg_payment_audit_immutable
    BEFORE UPDATE OR DELETE ON payment_audit_logs
    FOR EACH ROW EXECUTE FUNCTION revocart_payment_audit_immutable();
