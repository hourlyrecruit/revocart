-- Module 05: Pricing configuration, promotions/coupons, GST tax, shipping zones/rates and checkout idempotency.

ALTER TABLE cart_items ADD COLUMN IF NOT EXISTS category_id UUID;
ALTER TABLE cart_items ADD COLUMN IF NOT EXISTS variant_id UUID;
ALTER TABLE cart_items ADD COLUMN IF NOT EXISTS hsn_sac VARCHAR(20);

CREATE TABLE IF NOT EXISTS tax_configurations (
    id              UUID PRIMARY KEY,
    category_id     UUID,
    product_id      UUID,
    hsn_sac         VARCHAR(20)    NOT NULL,
    gst_rate        NUMERIC(5, 2)  NOT NULL CHECK (gst_rate >= 0 AND gst_rate <= 100),
    active          BOOLEAN        NOT NULL DEFAULT TRUE,
    created_by      UUID,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_tax_configuration_target CHECK (
        (category_id IS NOT NULL AND product_id IS NULL) OR (category_id IS NULL AND product_id IS NOT NULL))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tax_config_category ON tax_configurations (category_id) WHERE category_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_tax_config_product ON tax_configurations (product_id) WHERE product_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS gst_registration (
    id                  UUID PRIMARY KEY,
    legal_business_name VARCHAR(200) NOT NULL,
    business_address    TEXT         NOT NULL,
    gstin               VARCHAR(20)  NOT NULL,
    state               VARCHAR(100) NOT NULL,
    state_code          VARCHAR(5),
    invoice_series_prefix VARCHAR(20) NOT NULL DEFAULT 'RC-INV',
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    updated_by          UUID,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS coupons (
    id                      UUID PRIMARY KEY,
    code                    VARCHAR(40)    NOT NULL UNIQUE,
    description             TEXT,
    discount_type           VARCHAR(20)    NOT NULL CHECK (discount_type IN ('PERCENT', 'FIXED')),
    discount_value          NUMERIC(12, 2) NOT NULL CHECK (discount_value > 0),
    min_order_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (min_order_amount >= 0),
    max_discount_amount     NUMERIC(12, 2) CHECK (max_discount_amount IS NULL OR max_discount_amount >= 0),
    applicable_product_id   UUID,
    applicable_category_id  UUID,
    starts_at               TIMESTAMPTZ    NOT NULL,
    ends_at                 TIMESTAMPTZ    NOT NULL,
    usage_limit             INT            CHECK (usage_limit IS NULL OR usage_limit > 0),
    per_user_limit          INT            NOT NULL DEFAULT 1 CHECK (per_user_limit > 0),
    active                  BOOLEAN        NOT NULL DEFAULT TRUE,
    created_by              UUID,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_coupon_window CHECK (ends_at > starts_at)
);

CREATE TABLE IF NOT EXISTS coupon_redemptions (
    id                  UUID PRIMARY KEY,
    coupon_id           UUID           NOT NULL REFERENCES coupons (id),
    user_id             UUID           NOT NULL,
    checkout_reference  VARCHAR(80)    NOT NULL UNIQUE,
    order_id            UUID,
    discount_amount     NUMERIC(12, 2) NOT NULL CHECK (discount_amount >= 0),
    status              VARCHAR(20)    NOT NULL CHECK (status IN ('RESERVED', 'CONFIRMED', 'CANCELLED')),
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_coupon_redemptions_coupon_user ON coupon_redemptions (coupon_id, user_id, status);

CREATE TABLE IF NOT EXISTS promotion_rules (
    id                      UUID PRIMARY KEY,
    name                    VARCHAR(150)   NOT NULL,
    applicable_product_id   UUID,
    applicable_category_id  UUID,
    discount_type           VARCHAR(20)    NOT NULL CHECK (discount_type IN ('PERCENT', 'FIXED')),
    discount_value          NUMERIC(12, 2) NOT NULL CHECK (discount_value > 0),
    min_quantity            INT            NOT NULL DEFAULT 1 CHECK (min_quantity > 0),
    max_discount_amount     NUMERIC(12, 2) CHECK (max_discount_amount IS NULL OR max_discount_amount >= 0),
    starts_at               TIMESTAMPTZ    NOT NULL,
    ends_at                 TIMESTAMPTZ    NOT NULL,
    priority                INT            NOT NULL DEFAULT 0,
    active                  BOOLEAN        NOT NULL DEFAULT TRUE,
    created_by              UUID,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_promotion_window CHECK (ends_at > starts_at),
    CONSTRAINT chk_promotion_target CHECK (applicable_product_id IS NOT NULL OR applicable_category_id IS NOT NULL)
);

CREATE TABLE IF NOT EXISTS shipping_zones (
    id              UUID PRIMARY KEY,
    name            VARCHAR(150) NOT NULL,
    country         VARCHAR(100) NOT NULL DEFAULT 'India',
    state           VARCHAR(100),
    city            VARCHAR(100),
    pincode_prefix  VARCHAR(10),
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS shipping_rates (
    id                      UUID PRIMARY KEY,
    zone_id                 UUID           NOT NULL REFERENCES shipping_zones (id) ON DELETE CASCADE,
    rate_type               VARCHAR(20)    NOT NULL DEFAULT 'FIXED' CHECK (rate_type IN ('FIXED', 'COURIER')),
    courier_provider        VARCHAR(100),
    base_rate               NUMERIC(12, 2) NOT NULL CHECK (base_rate >= 0),
    free_shipping_threshold NUMERIC(12, 2) CHECK (free_shipping_threshold IS NULL OR free_shipping_threshold >= 0),
    subsidy_type            VARCHAR(20)    NOT NULL DEFAULT 'NONE' CHECK (subsidy_type IN ('NONE', 'PARTIAL', 'FULL')),
    subsidy_value           NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (subsidy_value >= 0),
    eta_min_days            INT            NOT NULL DEFAULT 1 CHECK (eta_min_days >= 0),
    eta_max_days            INT            NOT NULL DEFAULT 1 CHECK (eta_max_days >= eta_min_days),
    active                  BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_shipping_rates_zone ON shipping_rates (zone_id);

CREATE TABLE IF NOT EXISTS checkout_idempotency (
    id                  UUID PRIMARY KEY,
    user_id             UUID         NOT NULL,
    idempotency_key     VARCHAR(120) NOT NULL,
    request_hash        VARCHAR(64)  NOT NULL,
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')),
    order_id            UUID,
    response_payload    TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_checkout_idempotency UNIQUE (user_id, idempotency_key)
);
