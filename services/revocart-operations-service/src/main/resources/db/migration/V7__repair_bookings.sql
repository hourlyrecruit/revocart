CREATE TABLE repair_bookings (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    device VARCHAR(200) NOT NULL,
    issue VARCHAR(100) NOT NULL,
    store_id UUID,
    booking_date DATE NOT NULL,
    time_slot VARCHAR(50) NOT NULL,
    notes TEXT,
    estimate NUMERIC(12,2) NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'REQUESTED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_repair_bookings_user ON repair_bookings (user_id);
CREATE INDEX idx_repair_bookings_status ON repair_bookings (status);