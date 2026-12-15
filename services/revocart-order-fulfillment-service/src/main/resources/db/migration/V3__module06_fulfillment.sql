CREATE TABLE shipments (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    return_id UUID,
    shipment_direction VARCHAR(32) NOT NULL,
    carrier_code VARCHAR(64),
    tracking_number VARCHAR(128) UNIQUE,
    awb_ref VARCHAR(128),
    label_s3_key VARCHAR(500),
    shipment_status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE shipment_tracking_events (
    id UUID PRIMARY KEY,
    shipment_id UUID NOT NULL,
    carrier_event_id VARCHAR(255) NOT NULL,
    carrier_status VARCHAR(128),
    mapped_status VARCHAR(32),
    location VARCHAR(500),
    occurred_at TIMESTAMPTZ,
    raw_payload TEXT,
    received_at TIMESTAMPTZ NOT NULL,
    UNIQUE(shipment_id, carrier_event_id)
);
