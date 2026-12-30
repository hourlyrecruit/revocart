CREATE TABLE return_saga (
    id UUID PRIMARY KEY,
    return_id UUID,
    order_id UUID,
    user_id UUID,
    status VARCHAR(32) NOT NULL,
    current_step VARCHAR(64),
    failure_reason TEXT,
    compensation_status VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_return_saga_return ON return_saga (return_id);
CREATE INDEX idx_return_saga_order ON return_saga (order_id);
CREATE INDEX idx_return_saga_user ON return_saga (user_id);
