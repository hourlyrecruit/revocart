CREATE TABLE payment_transactions (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    buyer_id UUID NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    gateway_provider VARCHAR(32) NOT NULL DEFAULT 'RAZORPAY',
    gateway_order_ref VARCHAR(80) UNIQUE,
    gateway_payment_ref VARCHAR(80) UNIQUE,
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_payment_order_id ON payment_transactions(order_id);
CREATE INDEX idx_payment_buyer_id ON payment_transactions(buyer_id);
CREATE INDEX idx_payment_status_created ON payment_transactions(status,created_at);

CREATE TABLE payment_attempts (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment_transactions(id),
    attempt_no INTEGER NOT NULL,
    gateway_status VARCHAR(40),
    error_code VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_payment_attempt_no UNIQUE(payment_id,attempt_no)
);

CREATE TABLE payment_refunds (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment_transactions(id),
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    gateway_refund_ref VARCHAR(80) UNIQUE,
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    status VARCHAR(32) NOT NULL,
    reason VARCHAR(500),
    initiated_by VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_refunds_payment_id ON payment_refunds(payment_id);
CREATE INDEX idx_refunds_status ON payment_refunds(status);

CREATE TABLE payment_gateway_webhooks (
    id UUID PRIMARY KEY,
    provider VARCHAR(32) NOT NULL,
    gateway_event_id VARCHAR(120) NOT NULL UNIQUE,
    event_type VARCHAR(80) NOT NULL,
    signature_verified BOOLEAN NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    processing_status VARCHAR(32) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE payment_reconciliation_logs (
    id UUID PRIMARY KEY,
    target_type VARCHAR(20) NOT NULL,
    target_id UUID NOT NULL,
    local_status VARCHAR(40) NOT NULL,
    gateway_status VARCHAR(40),
    resolved BOOLEAN NOT NULL,
    notes VARCHAR(500),
    checked_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_reconciliation_target ON payment_reconciliation_logs(target_type,target_id,checked_at DESC);

CREATE TABLE partner_payouts (
    id UUID PRIMARY KEY,
    partner_id UUID NOT NULL,
    po_id UUID NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    payout_ref VARCHAR(80) UNIQUE,
    total_amount NUMERIC(12,2) NOT NULL CHECK (total_amount > 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    approved_by_admin_id UUID,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE partner_payout_items (
    id UUID PRIMARY KEY,
    payout_id UUID NOT NULL REFERENCES partner_payouts(id),
    payable_reference VARCHAR(100) NOT NULL,
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    topic VARCHAR(150) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX idx_outbox_unpublished ON outbox_events(published_at,created_at);

CREATE TABLE processed_events (
    id BIGSERIAL PRIMARY KEY,
    event_id VARCHAR(120) NOT NULL,
    consumer_group VARCHAR(120) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_processed_event_consumer UNIQUE(event_id,consumer_group)
);

CREATE TABLE order_refund_instructions (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    source_event_id VARCHAR(120) NOT NULL UNIQUE,
    event_type VARCHAR(40) NOT NULL,
    refund_eligible BOOLEAN NOT NULL,
    refund_amount NUMERIC(12,2),
    reason VARCHAR(500),
    processed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_order_refund_instructions_pending ON order_refund_instructions(order_id,processed,refund_eligible);
