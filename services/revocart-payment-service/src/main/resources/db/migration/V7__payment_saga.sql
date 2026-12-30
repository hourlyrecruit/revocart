CREATE TABLE payment_saga (
    id UUID PRIMARY KEY,
    payment_id UUID,
    order_id UUID,
    status VARCHAR(32) NOT NULL,
    current_step VARCHAR(64),
    failure_reason TEXT,
    compensation_status VARCHAR(32),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payment_saga_payment ON payment_saga (payment_id);
CREATE INDEX idx_payment_saga_order ON payment_saga (order_id);