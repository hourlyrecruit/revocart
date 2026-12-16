-- Module 08: Supplier procurement, media/homepage operations, courier configuration and versioned inspection checklists.

CREATE TABLE IF NOT EXISTS suppliers (
    id                  UUID PRIMARY KEY,
    supplier_code       VARCHAR(40)  NOT NULL UNIQUE,
    name                VARCHAR(200) NOT NULL,
    contact_person      VARCHAR(150),
    email               VARCHAR(255),
    phone               VARCHAR(30),
    address             TEXT,
    gstin               VARCHAR(20),
    payment_terms       TEXT,
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    notes               TEXT,
    created_by          UUID,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS purchase_orders (
    id                  UUID PRIMARY KEY,
    po_number           VARCHAR(50)  NOT NULL UNIQUE,
    supplier_id         UUID         NOT NULL REFERENCES suppliers (id),
    status              VARCHAR(30)  NOT NULL CHECK (status IN ('DRAFT', 'APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED')),
    currency            VARCHAR(3)   NOT NULL DEFAULT 'INR',
    subtotal            NUMERIC(14, 2) NOT NULL DEFAULT 0 CHECK (subtotal >= 0),
    tax_amount          NUMERIC(14, 2) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0),
    shipping_amount     NUMERIC(14, 2) NOT NULL DEFAULT 0 CHECK (shipping_amount >= 0),
    total_amount        NUMERIC(14, 2) NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
    expected_delivery   DATE,
    warehouse_id        UUID,
    notes               TEXT,
    created_by          UUID,
    approved_by         UUID,
    approved_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS purchase_order_items (
    id                  UUID PRIMARY KEY,
    purchase_order_id   UUID           NOT NULL REFERENCES purchase_orders (id) ON DELETE CASCADE,
    product_id          UUID,
    sku                 VARCHAR(64),
    description         VARCHAR(255)   NOT NULL,
    device_category     VARCHAR(80)    NOT NULL,
    brand               VARCHAR(100)   NOT NULL,
    model               VARCHAR(120)   NOT NULL,
    condition_grade     VARCHAR(40),
    serial_numbers      TEXT,
    imei_numbers        TEXT,
    quantity_ordered    INT            NOT NULL CHECK (quantity_ordered > 0),
    quantity_received   INT            NOT NULL DEFAULT 0 CHECK (quantity_received >= 0),
    unit_cost           NUMERIC(12, 2) NOT NULL CHECK (unit_cost >= 0),
    tax_rate            NUMERIC(5, 2)  NOT NULL DEFAULT 0 CHECK (tax_rate >= 0 AND tax_rate <= 100),
    line_total          NUMERIC(14, 2) NOT NULL CHECK (line_total >= 0),
    CONSTRAINT chk_po_item_received CHECK (quantity_received <= quantity_ordered)
);

CREATE TABLE IF NOT EXISTS purchase_order_receipts (
    id                  UUID PRIMARY KEY,
    receipt_reference   VARCHAR(50) NOT NULL UNIQUE,
    purchase_order_id   UUID        NOT NULL REFERENCES purchase_orders (id),
    idempotency_key     VARCHAR(120) UNIQUE,
    status              VARCHAR(20) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('PENDING', 'PROCESSING', 'POSTED', 'FAILED')),
    failure_reason      TEXT,
    received_by         UUID,
    received_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    notes               TEXT
);

CREATE TABLE IF NOT EXISTS purchase_order_receipt_items (
    id                  UUID PRIMARY KEY,
    receipt_id          UUID NOT NULL REFERENCES purchase_order_receipts (id) ON DELETE CASCADE,
    purchase_order_item_id UUID NOT NULL REFERENCES purchase_order_items (id),
    quantity_received   INT  NOT NULL CHECK (quantity_received > 0)
);

CREATE TABLE IF NOT EXISTS supplier_payments (
    id                  UUID PRIMARY KEY,
    payment_reference   VARCHAR(50)    NOT NULL UNIQUE,
    supplier_id         UUID           NOT NULL REFERENCES suppliers (id),
    purchase_order_id   UUID           REFERENCES purchase_orders (id),
    amount              NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    currency            VARCHAR(3)     NOT NULL DEFAULT 'INR',
    method              VARCHAR(30)    NOT NULL,
    provider_reference  VARCHAR(120),
    status              VARCHAR(20)    NOT NULL CHECK (status IN ('RECORDED', 'RECONCILED', 'FAILED')),
    paid_at             TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    reconciled_by       UUID,
    reconciled_at       TIMESTAMPTZ,
    notes               TEXT,
    created_by          UUID,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS media_assets (
    id              UUID PRIMARY KEY,
    storage_key     VARCHAR(255) NOT NULL UNIQUE,
    original_filename VARCHAR(255),
    content_type    VARCHAR(100) NOT NULL,
    size_bytes      BIGINT       NOT NULL CHECK (size_bytes >= 0),
    title           VARCHAR(200),
    alt_text        VARCHAR(255),
    category        VARCHAR(60),
    visibility      VARCHAR(20)  NOT NULL CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    metadata        TEXT,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    uploaded_by     UUID,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS banners (
    id                  UUID PRIMARY KEY,
    title               VARCHAR(200) NOT NULL,
    image_media_id      UUID         NOT NULL REFERENCES media_assets (id),
    target_url          TEXT,
    starts_at           TIMESTAMPTZ,
    ends_at             TIMESTAMPTZ,
    display_order       INT          NOT NULL DEFAULT 0,
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by          UUID,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS campaigns (
    id              UUID PRIMARY KEY,
    name            VARCHAR(200) NOT NULL,
    description     TEXT,
    starts_at       TIMESTAMPTZ,
    ends_at         TIMESTAMPTZ,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by      UUID,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS homepage_sections (
    id              UUID PRIMARY KEY,
    section_key     VARCHAR(100) NOT NULL,
    title           VARCHAR(200) NOT NULL,
    section_type    VARCHAR(40)  NOT NULL CHECK (section_type IN ('FEATURED_PRODUCTS', 'FEATURED_CATEGORIES', 'BANNERS', 'CAMPAIGNS')),
    display_order   INT          NOT NULL DEFAULT 0,
    starts_at       TIMESTAMPTZ,
    ends_at         TIMESTAMPTZ,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by      UUID,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS homepage_section_items (
    id              UUID PRIMARY KEY,
    section_id      UUID        NOT NULL REFERENCES homepage_sections (id) ON DELETE CASCADE,
    product_id      UUID,
    category_id     UUID,
    banner_id       UUID REFERENCES banners (id),
    campaign_id     UUID REFERENCES campaigns (id),
    media_id        UUID REFERENCES media_assets (id),
    display_order   INT         NOT NULL DEFAULT 0,
    active          BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_section_item_ref CHECK (
        product_id IS NOT NULL OR category_id IS NOT NULL OR banner_id IS NOT NULL OR campaign_id IS NOT NULL OR media_id IS NOT NULL)
);

CREATE TABLE IF NOT EXISTS courier_providers (
    id                      UUID PRIMARY KEY,
    code                    VARCHAR(40)  NOT NULL UNIQUE,
    name                    VARCHAR(150) NOT NULL,
    tracking_url_template   TEXT,
    api_base_url            TEXT,
    api_key_config_ref      VARCHAR(150),
    manual_selection_allowed BOOLEAN     NOT NULL DEFAULT TRUE,
    automatic_selection     BOOLEAN     NOT NULL DEFAULT FALSE,
    active                  BOOLEAN     NOT NULL DEFAULT TRUE,
    created_by              UUID,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS courier_service_regions (
    id              UUID PRIMARY KEY,
    courier_id      UUID         NOT NULL REFERENCES courier_providers (id) ON DELETE CASCADE,
    state           VARCHAR(100),
    city            VARCHAR(100),
    pincode_prefix  VARCHAR(10),
    base_cost       NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (base_cost >= 0),
    eta_min_days    INT          NOT NULL DEFAULT 1 CHECK (eta_min_days >= 0),
    eta_max_days    INT          NOT NULL DEFAULT 1 CHECK (eta_max_days >= eta_min_days),
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS courier_tracking_events (
    id              UUID PRIMARY KEY,
    shipment_id     UUID         NOT NULL,
    courier_code    VARCHAR(40)  NOT NULL,
    tracking_number VARCHAR(120),
    status          VARCHAR(40)  NOT NULL,
    location        VARCHAR(200),
    remarks         TEXT,
    source          VARCHAR(20)  NOT NULL CHECK (source IN ('MANUAL', 'AUTO', 'WEBHOOK')),
    event_time      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    recorded_by     UUID,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_courier_tracking_shipment ON courier_tracking_events (shipment_id, event_time DESC);

CREATE TABLE IF NOT EXISTS inspection_checklists (
    id              UUID PRIMARY KEY,
    category_id     UUID         NOT NULL,
    version         INT          NOT NULL CHECK (version > 0),
    name            VARCHAR(200) NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by      UUID,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_inspection_checklist_version UNIQUE (category_id, version)
);

CREATE TABLE IF NOT EXISTS inspection_checklist_items (
    id              UUID PRIMARY KEY,
    checklist_id    UUID         NOT NULL REFERENCES inspection_checklists (id) ON DELETE CASCADE,
    item_key        VARCHAR(80)  NOT NULL,
    label           VARCHAR(250) NOT NULL,
    description     TEXT,
    response_type   VARCHAR(20)  NOT NULL DEFAULT 'BOOLEAN' CHECK (response_type IN ('BOOLEAN', 'TEXT', 'NUMBER', 'SELECT')),
    options         TEXT,
    required        BOOLEAN      NOT NULL DEFAULT TRUE,
    display_order   INT          NOT NULL DEFAULT 0,
    CONSTRAINT uq_checklist_item_key UNIQUE (checklist_id, item_key)
);

CREATE TABLE IF NOT EXISTS acquisition_inspections (
    id                  UUID PRIMARY KEY,
    selling_request_id   UUID         NOT NULL,
    checklist_id         UUID         NOT NULL REFERENCES inspection_checklists (id),
    checklist_version    INT          NOT NULL,
    outcome             VARCHAR(30)  NOT NULL CHECK (outcome IN ('PASSED', 'FAILED', 'NEEDS_FURTHER_REVIEW')),
    findings            TEXT,
    responses           TEXT,
    inspector_id        UUID,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_acquisition_inspections_request ON acquisition_inspections (selling_request_id, created_at DESC);

CREATE TABLE IF NOT EXISTS acquisition_corrections (
    id               UUID PRIMARY KEY,
    selling_request_id UUID       NOT NULL REFERENCES selling_requests (id) ON DELETE CASCADE,
    field_name       VARCHAR(100) NOT NULL,
    corrected_value  TEXT         NOT NULL,
    reason           TEXT         NOT NULL,
    recorded_by      UUID,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_acquisition_corrections_request ON acquisition_corrections (selling_request_id, created_at ASC);
