-- Module 04: RevoCart-owned inventory management.
-- Tracks supplier stock receipts, customer-acquired used devices, individual units (IMEI/serial),
-- inspection, quality approval, refurbishment, warehouse location, lifecycle history and availability.

CREATE TABLE warehouses (
    id          UUID PRIMARY KEY,
    code        VARCHAR(32)  NOT NULL UNIQUE,
    name        VARCHAR(120) NOT NULL,
    address     TEXT,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

INSERT INTO warehouses (id, code, name, address)
VALUES ('40000000-0000-0000-0000-000000000001', 'MAIN-WH', 'RevoCart Main Warehouse', 'Bengaluru, India');

CREATE TABLE supplier_stock_receipts (
    id                          UUID PRIMARY KEY,
    receipt_reference           VARCHAR(40)  NOT NULL UNIQUE,
    supplier_name               VARCHAR(160) NOT NULL,
    supplier_invoice_reference  VARCHAR(100),
    warehouse_id                UUID         NOT NULL REFERENCES warehouses (id),
    received_by                 UUID         NOT NULL,
    notes                       TEXT,
    total_units                 INT          NOT NULL CHECK (total_units > 0),
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE inventory_devices (
    id                          UUID PRIMARY KEY,
    unit_code                   VARCHAR(40)    NOT NULL UNIQUE,
    source_type                 VARCHAR(30)    NOT NULL CHECK (source_type IN ('SUPPLIER_STOCK', 'CUSTOMER_ACQUISITION')),
    supplier_receipt_id         UUID           REFERENCES supplier_stock_receipts (id),
    selling_request_id          UUID           UNIQUE,
    selling_request_reference   VARCHAR(40),
    customer_id                 UUID,
    customer_name               VARCHAR(150),
    customer_phone              VARCHAR(30),
    customer_city               VARCHAR(100),
    customer_state              VARCHAR(100),
    catalog_product_id          UUID,
    sku                         VARCHAR(64),
    device_category             VARCHAR(50)    NOT NULL,
    brand                       VARCHAR(100)   NOT NULL,
    model                       VARCHAR(120)   NOT NULL,
    variant                     VARCHAR(100),
    storage                     VARCHAR(50),
    purchase_year               INT,
    imei                        VARCHAR(40),
    serial_number               VARCHAR(100),
    acquisition_cost            NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (acquisition_cost >= 0),
    currency                    VARCHAR(3)     NOT NULL DEFAULT 'INR',
    condition_grade             VARCHAR(20)    NOT NULL DEFAULT 'USED'
                                CHECK (condition_grade IN ('NEW', 'USED', 'GRADE_A', 'GRADE_B', 'GRADE_C', 'SCRAP')),
    inspection_result           VARCHAR(30),
    inspection_findings         TEXT,
    inspection_tests            JSONB,
    condition_checklist         JSONB          NOT NULL DEFAULT '{}'::jsonb,
    quality_status              VARCHAR(20)    NOT NULL DEFAULT 'PENDING'
                                CHECK (quality_status IN ('PENDING', 'PASSED', 'FAILED')),
    refurbishment_status        VARCHAR(25)    NOT NULL DEFAULT 'NOT_REQUIRED'
                                CHECK (refurbishment_status IN ('NOT_REQUIRED', 'REQUIRED', 'IN_PROGRESS', 'COMPLETED')),
    status                      VARCHAR(30)    NOT NULL DEFAULT 'INTAKE_PENDING'
                                CHECK (status IN ('INTAKE_PENDING', 'REFURBISHMENT_REQUIRED', 'REFURB_IN_PROGRESS',
                                                  'QUALITY_APPROVAL', 'AVAILABLE', 'SCRAPPED')),
    warehouse_id                UUID           NOT NULL REFERENCES warehouses (id),
    notes                       TEXT,
    created_by                  UUID,
    updated_by                  UUID,
    created_at                  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    version                     INT            NOT NULL DEFAULT 0,
    CONSTRAINT chk_acquired_reference CHECK (source_type <> 'CUSTOMER_ACQUISITION' OR selling_request_id IS NOT NULL),
    CONSTRAINT chk_supplier_reference CHECK (source_type <> 'SUPPLIER_STOCK' OR supplier_receipt_id IS NOT NULL)
);

CREATE UNIQUE INDEX uq_inventory_devices_imei ON inventory_devices (UPPER(imei)) WHERE imei IS NOT NULL;
CREATE UNIQUE INDEX uq_inventory_devices_serial ON inventory_devices (UPPER(serial_number)) WHERE serial_number IS NOT NULL;
CREATE INDEX idx_inventory_devices_status ON inventory_devices (status, updated_at DESC);
CREATE INDEX idx_inventory_devices_source ON inventory_devices (source_type, created_at DESC);
CREATE INDEX idx_inventory_devices_catalog ON inventory_devices (catalog_product_id, status);
CREATE INDEX idx_inventory_devices_warehouse ON inventory_devices (warehouse_id);
CREATE INDEX idx_inventory_devices_selling_request ON inventory_devices (selling_request_id);

CREATE TABLE inventory_quality_checks (
    id          UUID PRIMARY KEY,
    device_id   UUID        NOT NULL REFERENCES inventory_devices (id) ON DELETE CASCADE,
    check_type  VARCHAR(60) NOT NULL,
    result      VARCHAR(10) NOT NULL CHECK (result IN ('PASS', 'FAIL')),
    notes       TEXT,
    checked_by  UUID        NOT NULL,
    checked_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inventory_quality_device ON inventory_quality_checks (device_id, checked_at DESC);

CREATE TABLE inventory_refurbishment_tasks (
    id           UUID PRIMARY KEY,
    device_id    UUID        NOT NULL REFERENCES inventory_devices (id) ON DELETE CASCADE,
    task_type    VARCHAR(60) NOT NULL,
    status       VARCHAR(20) NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    assigned_to  UUID,
    notes        TEXT,
    created_by   UUID        NOT NULL,
    started_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    completed_by UUID
);

CREATE INDEX idx_inventory_refurb_device ON inventory_refurbishment_tasks (device_id, started_at DESC);

CREATE TABLE inventory_movements (
    id                 UUID PRIMARY KEY,
    device_id          UUID        NOT NULL REFERENCES inventory_devices (id) ON DELETE CASCADE,
    movement_type      VARCHAR(40) NOT NULL,
    from_status        VARCHAR(30),
    to_status          VARCHAR(30),
    from_warehouse_id  UUID        REFERENCES warehouses (id),
    to_warehouse_id    UUID        REFERENCES warehouses (id),
    reference_type     VARCHAR(40),
    reference_id       UUID,
    details            TEXT,
    actor_id           UUID,
    actor_role         VARCHAR(20) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inventory_movements_device ON inventory_movements (device_id, created_at ASC);
CREATE INDEX idx_inventory_movements_type ON inventory_movements (movement_type, created_at DESC);
