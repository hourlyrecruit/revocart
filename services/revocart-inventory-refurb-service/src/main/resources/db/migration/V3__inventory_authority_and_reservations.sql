-- Module 04: authoritative inventory, store mapping, quantity stock and reservations (OD-08).
--
-- M04 becomes the single source of truth for stock and inventory availability.
-- Catalog keeps product master data only; catalog stock is no longer authoritative.
-- The schema supports both serialized units (inventory_devices) and quantity stock
-- (inventory_stock_items) without forcing every catalog product into the device model.

-- ------------------------------------------------------------------ Locations
-- Warehouses remain M04-owned inventory locations. A logical store reference links an
-- inventory location to the M08 store master without cross-database access.
ALTER TABLE warehouses
    ADD COLUMN location_type VARCHAR(20) NOT NULL DEFAULT 'WAREHOUSE'
        CHECK (location_type IN ('WAREHOUSE', 'STORE')),
    ADD COLUMN store_id UUID;

CREATE UNIQUE INDEX uq_warehouses_store_id ON warehouses (store_id) WHERE store_id IS NOT NULL;

-- ------------------------------------------------------------------ Product configuration
CREATE TABLE inventory_product_configs (
    catalog_product_id  UUID PRIMARY KEY,
    inventory_model     VARCHAR(20) NOT NULL CHECK (inventory_model IN ('SERIALIZED', 'QUANTITY')),
    low_stock_threshold INT         NOT NULL DEFAULT 0 CHECK (low_stock_threshold >= 0),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ------------------------------------------------------------------ Quantity stock
CREATE TABLE inventory_stock_items (
    id                  UUID PRIMARY KEY,
    catalog_product_id  UUID        NOT NULL,
    variant_key         VARCHAR(64) NOT NULL DEFAULT '',
    warehouse_id        UUID        NOT NULL REFERENCES warehouses (id),
    sku                 VARCHAR(64),
    on_hand_quantity    INT         NOT NULL DEFAULT 0 CHECK (on_hand_quantity >= 0),
    reserved_quantity   INT         NOT NULL DEFAULT 0 CHECK (reserved_quantity >= 0),
    low_stock_threshold INT         NOT NULL DEFAULT 0 CHECK (low_stock_threshold >= 0),
    last_unit_cost      NUMERIC(12, 2),
    currency            VARCHAR(3)  NOT NULL DEFAULT 'INR',
    version             INT         NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_inventory_stock_item UNIQUE (catalog_product_id, variant_key, warehouse_id),
    CONSTRAINT chk_inventory_stock_reserved CHECK (reserved_quantity <= on_hand_quantity)
);

CREATE INDEX idx_inventory_stock_product ON inventory_stock_items (catalog_product_id);
CREATE INDEX idx_inventory_stock_warehouse ON inventory_stock_items (warehouse_id);
CREATE INDEX idx_inventory_stock_low_stock ON inventory_stock_items (warehouse_id)
    WHERE low_stock_threshold > 0;

CREATE TABLE inventory_stock_movements (
    id              UUID PRIMARY KEY,
    stock_item_id   UUID        NOT NULL REFERENCES inventory_stock_items (id),
    movement_type   VARCHAR(40) NOT NULL,
    quantity_delta  INT         NOT NULL DEFAULT 0,
    reserved_delta  INT         NOT NULL DEFAULT 0,
    on_hand_after   INT         NOT NULL,
    reserved_after  INT         NOT NULL,
    unit_cost       NUMERIC(12, 2),
    currency        VARCHAR(3),
    reference_type  VARCHAR(40),
    reference_id    UUID,
    reason          VARCHAR(255),
    actor_id        UUID,
    actor_role      VARCHAR(20) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inventory_stock_movements_item
    ON inventory_stock_movements (stock_item_id, created_at ASC);
CREATE INDEX idx_inventory_stock_movements_reference
    ON inventory_stock_movements (reference_type, reference_id);

-- Stock transfers are recorded as their own business document. Quantity movements are
-- written against both locations; serialized device moves continue to use inventory_movements.
CREATE TABLE inventory_stock_transfers (
    id                  UUID PRIMARY KEY,
    transfer_reference  VARCHAR(40) NOT NULL UNIQUE,
    catalog_product_id  UUID        NOT NULL,
    variant_key         VARCHAR(64) NOT NULL DEFAULT '',
    from_warehouse_id   UUID        NOT NULL REFERENCES warehouses (id),
    to_warehouse_id     UUID        NOT NULL REFERENCES warehouses (id),
    quantity            INT         NOT NULL CHECK (quantity > 0),
    status              VARCHAR(20) NOT NULL DEFAULT 'COMPLETED'
                        CHECK (status IN ('COMPLETED', 'CANCELLED')),
    note                TEXT,
    actor_id            UUID,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_inventory_transfer_locations CHECK (from_warehouse_id <> to_warehouse_id)
);

CREATE INDEX idx_inventory_stock_transfers_created
    ON inventory_stock_transfers (created_at DESC);

-- ------------------------------------------------------------------ Reservations
CREATE TABLE inventory_reservations (
    id                    UUID PRIMARY KEY,
    reservation_reference VARCHAR(64) NOT NULL UNIQUE,
    reference_type        VARCHAR(30) NOT NULL CHECK (reference_type IN ('CHECKOUT', 'ORDER')),
    reference_id          UUID,
    customer_id           UUID,
    status                VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'COMMITTED', 'RELEASED', 'EXPIRED')),
    expires_at            TIMESTAMPTZ NOT NULL,
    committed_at          TIMESTAMPTZ,
    released_at           TIMESTAMPTZ,
    release_reason        VARCHAR(255),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inventory_reservations_expiry ON inventory_reservations (status, expires_at);
CREATE INDEX idx_inventory_reservations_reference ON inventory_reservations (reference_type, reference_id);

CREATE TABLE inventory_reservation_items (
    id                  UUID PRIMARY KEY,
    reservation_id      UUID        NOT NULL REFERENCES inventory_reservations (id) ON DELETE CASCADE,
    line_type           VARCHAR(20) NOT NULL CHECK (line_type IN ('SERIALIZED', 'QUANTITY')),
    catalog_product_id  UUID        NOT NULL,
    inventory_device_id UUID        REFERENCES inventory_devices (id),
    stock_item_id       UUID        REFERENCES inventory_stock_items (id),
    warehouse_id        UUID        REFERENCES warehouses (id),
    quantity            INT         NOT NULL CHECK (quantity > 0),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_inventory_reservation_target CHECK (
        (line_type = 'SERIALIZED' AND inventory_device_id IS NOT NULL
            AND stock_item_id IS NULL AND quantity = 1)
        OR
        (line_type = 'QUANTITY' AND stock_item_id IS NOT NULL
            AND inventory_device_id IS NULL)
    )
);

CREATE INDEX idx_inventory_reservation_items_reservation
    ON inventory_reservation_items (reservation_id);
CREATE INDEX idx_inventory_reservation_items_device
    ON inventory_reservation_items (inventory_device_id)
    WHERE inventory_device_id IS NOT NULL;

-- ------------------------------------------------------------------ Device lifecycle
-- Reserved units cannot be sold or reserved twice. SOLD is terminal for a completed sale.
ALTER TABLE inventory_devices DROP CONSTRAINT IF EXISTS inventory_devices_status_check;
ALTER TABLE inventory_devices ADD CONSTRAINT inventory_devices_status_check
    CHECK (status IN ('INTAKE_PENDING', 'REFURBISHMENT_REQUIRED', 'REFURB_IN_PROGRESS',
                      'QUALITY_APPROVAL', 'AVAILABLE', 'RESERVED', 'SOLD', 'SCRAPPED'));
ALTER TABLE inventory_devices
    ADD COLUMN reserved_by_reservation_id UUID,
    ADD COLUMN reserved_at                 TIMESTAMPTZ;

CREATE INDEX idx_inventory_devices_reservation
    ON inventory_devices (reserved_by_reservation_id)
    WHERE reserved_by_reservation_id IS NOT NULL;

-- ------------------------------------------------------------------ Baseline quantity stock
-- The initial catalog seed carried stock counters. Move that baseline into M04 so the
-- single source of truth starts with the same demo quantities. Existing deployments with
-- non-seed products require a one-time stock import through the admin stock API.
INSERT INTO inventory_product_configs (catalog_product_id, inventory_model, low_stock_threshold)
VALUES
    ('30000000-0000-0000-0000-000000000001', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000002', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000003', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000004', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000005', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000006', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000007', 'QUANTITY', 0),
    ('30000000-0000-0000-0000-000000000008', 'QUANTITY', 0);

INSERT INTO inventory_stock_items
    (id, catalog_product_id, variant_key, warehouse_id, sku, on_hand_quantity, reserved_quantity,
     low_stock_threshold, currency, created_at, updated_at)
VALUES
    ('44000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', '',
     '40000000-0000-0000-0000-000000000001', 'RC-PH-IP15-128', 12, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000002', '',
     '40000000-0000-0000-0000-000000000001', 'RC-PH-SS24-256', 10, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000003', '30000000-0000-0000-0000-000000000003', '',
     '40000000-0000-0000-0000-000000000001', 'RC-PH-ONEPLUS12R', 8, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000004', '30000000-0000-0000-0000-000000000004', '',
     '40000000-0000-0000-0000-000000000001', 'RC-LP-MBA-M2', 6, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000005', '30000000-0000-0000-0000-000000000005', '',
     '40000000-0000-0000-0000-000000000001', 'RC-LP-THINKPAD-E14', 5, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000006', '30000000-0000-0000-0000-000000000006', '',
     '40000000-0000-0000-0000-000000000001', 'RC-TB-IPADAIR-64', 7, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000007', '30000000-0000-0000-0000-000000000007', '',
     '40000000-0000-0000-0000-000000000001', 'RC-AU-SONY-WH5', 15, 0, 0, 'INR', NOW(), NOW()),
    ('44000000-0000-0000-0000-000000000008', '30000000-0000-0000-0000-000000000008', '',
     '40000000-0000-0000-0000-000000000001', 'RC-WT-GALAXY-W6', 9, 0, 0, 'INR', NOW(), NOW());

INSERT INTO inventory_stock_movements
    (id, stock_item_id, movement_type, quantity_delta, reserved_delta, on_hand_after, reserved_after,
     reference_type, reason, actor_role, created_at)
VALUES
    ('45500000-0000-0000-0000-000000000001', '44000000-0000-0000-0000-000000000001',
     'OPENING_BALANCE', 12, 0, 12, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000002', '44000000-0000-0000-0000-000000000002',
     'OPENING_BALANCE', 10, 0, 10, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000003', '44000000-0000-0000-0000-000000000003',
     'OPENING_BALANCE', 8, 0, 8, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000004', '44000000-0000-0000-0000-000000000004',
     'OPENING_BALANCE', 6, 0, 6, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000005', '44000000-0000-0000-0000-000000000005',
     'OPENING_BALANCE', 5, 0, 5, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000006', '44000000-0000-0000-0000-000000000006',
     'OPENING_BALANCE', 7, 0, 7, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000007', '44000000-0000-0000-0000-000000000007',
     'OPENING_BALANCE', 15, 0, 15, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW()),
    ('45500000-0000-0000-0000-000000000008', '44000000-0000-0000-0000-000000000008',
     'OPENING_BALANCE', 9, 0, 9, 0, 'BOOTSTRAP', 'Catalog V2 seed quantity imported into M04.', 'SYSTEM', NOW());
