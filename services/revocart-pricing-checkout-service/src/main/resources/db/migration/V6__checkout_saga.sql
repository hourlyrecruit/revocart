CREATE TABLE checkout_saga (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    reservation_reference VARCHAR(64),
    order_id UUID,
    status VARCHAR(32) NOT NULL,
    current_step VARCHAR(64),
    failure_reason TEXT,
    compensation_status VARCHAR(32),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_checkout_saga_user ON checkout_saga (user_id, created_at);
CREATE INDEX idx_checkout_saga_reservation ON checkout_saga (reservation_reference);