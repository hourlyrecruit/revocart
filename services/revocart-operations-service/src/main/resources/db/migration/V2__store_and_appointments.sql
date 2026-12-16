-- Module 08: Store locations, availability configuration, and used-mobile visit appointments.

CREATE TABLE stores (
    id                      UUID PRIMARY KEY,
    code                    VARCHAR(30)  NOT NULL UNIQUE,
    name                    VARCHAR(160) NOT NULL,
    address_line1           VARCHAR(255) NOT NULL,
    address_line2           VARCHAR(255),
    city                    VARCHAR(100) NOT NULL,
    state                   VARCHAR(100) NOT NULL,
    pincode                 VARCHAR(20)  NOT NULL,
    phone                   VARCHAR(30)  NOT NULL,
    email                   VARCHAR(255),
    working_days            VARCHAR(60)  NOT NULL DEFAULT 'MON,TUE,WED,THU,FRI,SAT',
    open_time               TIME         NOT NULL DEFAULT '10:00',
    close_time              TIME         NOT NULL DEFAULT '19:00',
    slot_duration_minutes   INT          NOT NULL DEFAULT 60 CHECK (slot_duration_minutes > 0),
    max_bookings_per_slot   INT          NOT NULL DEFAULT 1 CHECK (max_bookings_per_slot > 0),
    latitude                NUMERIC(9, 6),
    longitude               NUMERIC(9, 6),
    active                  BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE appointments (
    id                 UUID PRIMARY KEY,
    selling_request_id UUID         NOT NULL UNIQUE,
    customer_id        UUID         NOT NULL,
    store_id           UUID         REFERENCES stores (id),
    visit_type         VARCHAR(20)  NOT NULL CHECK (visit_type IN ('HOME_VISIT', 'STORE_VISIT')),
    scheduled_start    TIMESTAMPTZ  NOT NULL,
    scheduled_end      TIMESTAMPTZ  NOT NULL,
    status             VARCHAR(20)  NOT NULL CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED', 'MISSED')),
    address_line1      VARCHAR(255),
    address_line2      VARCHAR(255),
    city               VARCHAR(100),
    state              VARCHAR(100),
    pincode            VARCHAR(20),
    notes              TEXT,
    reschedule_count   INT          NOT NULL DEFAULT 0,
    cancellation_reason TEXT,
    created_by         UUID,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CHECK (scheduled_end > scheduled_start),
    CHECK (visit_type <> 'STORE_VISIT' OR store_id IS NOT NULL)
);

CREATE INDEX idx_appointments_store_slot ON appointments (store_id, scheduled_start, scheduled_end);
CREATE INDEX idx_appointments_scheduled ON appointments (status, scheduled_start);
CREATE INDEX idx_appointments_customer ON appointments (customer_id, scheduled_start);

CREATE TABLE appointment_history (
    id                UUID PRIMARY KEY,
    appointment_id    UUID         NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    event             VARCHAR(30)  NOT NULL,
    previous_start    TIMESTAMPTZ,
    new_start         TIMESTAMPTZ,
    previous_store_id UUID,
    new_store_id      UUID,
    reason            TEXT,
    actor_id          UUID,
    actor_role        VARCHAR(20)  NOT NULL,
    occurred_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_appointment_history_appointment ON appointment_history (appointment_id, occurred_at);

INSERT INTO stores (id, code, name, address_line1, city, state, pincode, phone, email,
                    working_days, open_time, close_time, slot_duration_minutes, max_bookings_per_slot,
                    latitude, longitude, active)
VALUES
    ('80000000-0000-0000-0000-000000000001', 'RC-MUM-ANH', 'RevoCart Andheri Store',
     'Ground Floor, Crystal Point, Andheri East', 'Mumbai', 'Maharashtra', '400069', '+912266001100',
     'andheri@revocart.example', 'MON,TUE,WED,THU,FRI,SAT', '10:00', '19:00', 60, 2, 19.113600, 72.869700, TRUE),
    ('80000000-0000-0000-0000-000000000002', 'RC-BLR-IND', 'RevoCart Indiranagar Store',
     'No. 412, 100 Feet Road, Indiranagar', 'Bengaluru', 'Karnataka', '560038', '+918045601100',
     'indiranagar@revocart.example', 'MON,TUE,WED,THU,FRI,SAT', '10:00', '19:00', 60, 2, 12.971900, 77.641200, TRUE),
    ('80000000-0000-0000-0000-000000000003', 'RC-DEL-CP', 'RevoCart Connaught Place Store',
     'Shop 12, Inner Circle, Connaught Place', 'New Delhi', 'Delhi', '110001', '+911145601100',
     'connaughtplace@revocart.example', 'MON,TUE,WED,THU,FRI,SAT', '11:00', '20:00', 60, 2, 28.631500, 77.216700, TRUE);
