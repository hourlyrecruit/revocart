CREATE TABLE retail_prices (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL,
    base_mrp NUMERIC(12,2),
    selling_price NUMERIC(12,2) NOT NULL CHECK (selling_price >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT retail_price_period_ck CHECK (effective_to IS NULL OR effective_to > effective_from)
);
CREATE INDEX retail_prices_product_effective_idx ON retail_prices(product_id, effective_from DESC);
CREATE UNIQUE INDEX retail_prices_one_current_per_product ON retail_prices(product_id) WHERE effective_to IS NULL;

CREATE TABLE price_audit_logs (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(32) NOT NULL,
    old_mrp NUMERIC(12,2),
    old_selling_price NUMERIC(12,2),
    new_mrp NUMERIC(12,2),
    new_selling_price NUMERIC(12,2),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE promotion_audit_logs (
    id UUID PRIMARY KEY,
    promotion_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(32) NOT NULL,
    code VARCHAR(64),
    details TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE promotions (
    id UUID PRIMARY KEY,
    code VARCHAR(64) UNIQUE,
    name VARCHAR(120) NOT NULL,
    promotion_type VARCHAR(16) NOT NULL CHECK (promotion_type IN ('CAMPAIGN','COUPON')),
    discount_type VARCHAR(16) NOT NULL CHECK (discount_type IN ('PERCENTAGE','FIXED')),
    discount_value NUMERIC(12,2) NOT NULL CHECK (discount_value > 0),
    product_id UUID,
    max_total_uses INTEGER CHECK (max_total_uses IS NULL OR max_total_uses > 0),
    max_uses_per_buyer INTEGER CHECK (max_uses_per_buyer IS NULL OR max_uses_per_buyer > 0),
    reserved_uses INTEGER NOT NULL DEFAULT 0,
    redeemed_uses INTEGER NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    creation_idempotency_key VARCHAR(128) UNIQUE,
    request_fingerprint VARCHAR(64),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT promotion_period_ck CHECK (ends_at IS NULL OR ends_at > starts_at)
);

CREATE TABLE carts (
    id UUID PRIMARY KEY,
    buyer_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','CHECKED_OUT')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX carts_one_active_per_buyer ON carts(buyer_id) WHERE status = 'ACTIVE';
CREATE TABLE cart_items (
    id UUID PRIMARY KEY,
    cart_id UUID NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    product_id UUID NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0 AND quantity <= 99),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT cart_items_product_uk UNIQUE (cart_id, product_id)
);

CREATE TABLE checkout_sessions (
    id UUID PRIMARY KEY,
    buyer_id UUID NOT NULL,
    cart_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    reservation_id UUID,
    order_id UUID,
    payment_intent_id UUID,
    gateway_order_ref VARCHAR(160),
    currency VARCHAR(3) NOT NULL,
    subtotal NUMERIC(12,2) NOT NULL,
    discount_total NUMERIC(12,2) NOT NULL,
    tax_total NUMERIC(12,2) NOT NULL,
    shipping_fee NUMERIC(12,2) NOT NULL,
    grand_total NUMERIC(12,2) NOT NULL,
    coupon_code VARCHAR(64),
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT checkout_buyer_idempotency_uk UNIQUE (buyer_id, idempotency_key)
);
CREATE INDEX checkout_order_idx ON checkout_sessions(order_id);

CREATE TABLE checkout_line_snapshots (
    id UUID PRIMARY KEY,
    checkout_id UUID NOT NULL REFERENCES checkout_sessions(id) ON DELETE CASCADE,
    product_id UUID NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price NUMERIC(12,2) NOT NULL,
    discount_amount NUMERIC(12,2) NOT NULL,
    line_total NUMERIC(12,2) NOT NULL
);

CREATE TABLE coupon_redemptions (
    id UUID PRIMARY KEY,
    promotion_id UUID NOT NULL,
    buyer_id UUID NOT NULL,
    checkout_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('RESERVED','REDEEMED','RELEASED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT coupon_checkout_uk UNIQUE (promotion_id, checkout_id)
);
CREATE INDEX coupon_buyer_usage_idx ON coupon_redemptions(promotion_id, buyer_id, status);

CREATE TABLE processed_events (
    event_id UUID NOT NULL,
    consumer_group VARCHAR(120) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, consumer_group)
);
CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    event_type VARCHAR(160) NOT NULL,
    topic VARCHAR(200) NOT NULL,
    aggregate_id UUID NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);
CREATE INDEX outbox_unpublished_idx ON outbox_events(created_at) WHERE published_at IS NULL;
