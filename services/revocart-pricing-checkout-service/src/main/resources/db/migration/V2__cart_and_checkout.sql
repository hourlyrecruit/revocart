-- Module 05: Buyer cart and checkout coordination tables.

CREATE TABLE carts (
    id          UUID PRIMARY KEY,
    customer_id UUID        NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE cart_items (
    id          UUID PRIMARY KEY,
    cart_id     UUID           NOT NULL REFERENCES carts (id) ON DELETE CASCADE,
    product_id  UUID           NOT NULL,
    sku         VARCHAR(64)    NOT NULL,
    name        VARCHAR(200)   NOT NULL,
    brand       VARCHAR(100)   NOT NULL,
    image_url   TEXT,
    product_type VARCHAR(20)   NOT NULL,
    unit_price  NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    currency    VARCHAR(3)     NOT NULL DEFAULT 'INR',
    quantity    INT            NOT NULL CHECK (quantity > 0),
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cart_items_product UNIQUE (cart_id, product_id)
);

CREATE INDEX idx_cart_items_cart_id ON cart_items (cart_id);
