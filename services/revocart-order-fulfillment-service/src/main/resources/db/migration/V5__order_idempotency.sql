-- Idempotency ledger for order creation (OD-13 foundation).
-- Mirrors the checkout_idempotency pattern in revocart-pricing-checkout-service.
CREATE TABLE IF NOT EXISTS order_idempotency (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    request_hash VARCHAR(128) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    order_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_order_idempotency_user_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT fk_order_idempotency_order FOREIGN KEY (order_id) REFERENCES orders(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_order_idempotency_status ON order_idempotency(status);
CREATE INDEX IF NOT EXISTS idx_order_idempotency_order ON order_idempotency(order_id);
