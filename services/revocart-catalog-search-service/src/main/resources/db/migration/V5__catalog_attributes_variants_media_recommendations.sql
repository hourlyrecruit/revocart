-- Module 03: product attributes, variants, product media and rule-based recommendation configuration.
-- M03 remains the product owner; stock quantities are not stored here.

ALTER TABLE catalog_products ADD COLUMN IF NOT EXISTS compare_price NUMERIC(12, 2);
ALTER TABLE catalog_products ADD COLUMN IF NOT EXISTS model VARCHAR(120);

CREATE TABLE IF NOT EXISTS product_attributes (
    id          UUID PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE,
    slug        VARCHAR(100) NOT NULL UNIQUE,
    data_type   VARCHAR(20)  NOT NULL CHECK (data_type IN ('TEXT', 'NUMBER', 'BOOLEAN')),
    unit        VARCHAR(30),
    filterable  BOOLEAN      NOT NULL DEFAULT TRUE,
    display_order INT        NOT NULL DEFAULT 0,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS product_variants (
    id             UUID PRIMARY KEY,
    product_id     UUID         NOT NULL REFERENCES catalog_products (id) ON DELETE CASCADE,
    sku            VARCHAR(64)  NOT NULL UNIQUE,
    name           VARCHAR(150) NOT NULL,
    price_override NUMERIC(12, 2),
    attributes     JSONB        NOT NULL DEFAULT '{}'::jsonb,
    image_url      VARCHAR(500),
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_product_variants_product ON product_variants (product_id);

CREATE TABLE IF NOT EXISTS product_attribute_values (
    id            UUID PRIMARY KEY,
    product_id    UUID         NOT NULL REFERENCES catalog_products (id) ON DELETE CASCADE,
    variant_id    UUID         REFERENCES product_variants (id) ON DELETE CASCADE,
    attribute_id  UUID         NOT NULL REFERENCES product_attributes (id) ON DELETE CASCADE,
    value_text    TEXT,
    value_number  NUMERIC(14, 4),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (product_id, variant_id, attribute_id)
);

CREATE INDEX IF NOT EXISTS idx_product_attribute_values_product ON product_attribute_values (product_id, attribute_id);

CREATE TABLE IF NOT EXISTS product_media (
    id            UUID PRIMARY KEY,
    product_id    UUID         NOT NULL REFERENCES catalog_products (id) ON DELETE CASCADE,
    variant_id    UUID         REFERENCES product_variants (id) ON DELETE CASCADE,
    url           VARCHAR(500) NOT NULL,
    media_type    VARCHAR(20)  NOT NULL DEFAULT 'IMAGE' CHECK (media_type IN ('IMAGE', 'VIDEO', 'DOCUMENT')),
    alt_text      VARCHAR(255),
    display_order INT          NOT NULL DEFAULT 0,
    primary_media BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_product_media_product ON product_media (product_id, display_order);

CREATE TABLE IF NOT EXISTS recommendation_rules (
    id          UUID PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    rule_type   VARCHAR(40)  NOT NULL CHECK (rule_type IN ('FEATURED_FIRST', 'SAME_CATEGORY', 'SAME_BRAND', 'PRICE_NEAR', 'CART_COMPLEMENTARY')),
    priority    INT          NOT NULL DEFAULT 0,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    parameters  JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
