-- Module 06: Customer orders, order items, and order status history.

CREATE TABLE orders (
    id                UUID PRIMARY KEY,
    order_number      VARCHAR(40)    NOT NULL UNIQUE,
    user_id           UUID           NOT NULL,
    status            VARCHAR(30)    NOT NULL,
    subtotal          NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
    shipping_fee      NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (shipping_fee >= 0),
    total             NUMERIC(12, 2) NOT NULL CHECK (total >= 0),
    currency          VARCHAR(3)     NOT NULL DEFAULT 'INR',
    ship_full_name    VARCHAR(150)   NOT NULL,
    ship_phone        VARCHAR(30)    NOT NULL,
    ship_line1        VARCHAR(255)   NOT NULL,
    ship_line2        VARCHAR(255),
    ship_city         VARCHAR(100)   NOT NULL,
    ship_state        VARCHAR(100)   NOT NULL,
    ship_pincode      VARCHAR(20)    NOT NULL,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_orders_user_id ON orders (user_id, created_at DESC);
CREATE INDEX idx_orders_status ON orders (status, created_at DESC);

CREATE TABLE order_items (
    id            UUID PRIMARY KEY,
    order_id      UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id    UUID           NOT NULL,
    sku           VARCHAR(64)    NOT NULL,
    name          VARCHAR(200)   NOT NULL,
    image_url     TEXT,
    product_type  VARCHAR(20)    NOT NULL,
    unit_price    NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    quantity      INT            NOT NULL CHECK (quantity > 0),
    line_total    NUMERIC(12, 2) NOT NULL CHECK (line_total >= 0)
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);

CREATE TABLE order_status_history (
    id           UUID PRIMARY KEY,
    order_id     UUID         NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    from_status  VARCHAR(30),
    to_status    VARCHAR(30)  NOT NULL,
    actor_id     UUID,
    actor_role   VARCHAR(20)  NOT NULL,
    note         TEXT,
    occurred_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_order_status_history_order ON order_status_history (order_id, occurred_at);
