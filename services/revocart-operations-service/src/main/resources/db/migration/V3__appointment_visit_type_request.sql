-- Denormalized customer/request labels let operations staff manage appointments
-- without cross-service joins. The acquisition service remains the source of truth.

ALTER TABLE appointments
    ADD COLUMN IF NOT EXISTS selling_request_reference VARCHAR(40),
    ADD COLUMN IF NOT EXISTS customer_name VARCHAR(150),
    ADD COLUMN IF NOT EXISTS customer_phone VARCHAR(30),
    ADD COLUMN IF NOT EXISTS updated_by UUID;

CREATE INDEX IF NOT EXISTS idx_appointments_request ON appointments (selling_request_id);
