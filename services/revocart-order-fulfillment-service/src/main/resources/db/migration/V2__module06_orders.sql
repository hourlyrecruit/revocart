CREATE TABLE orders (
    id UUID PRIMARY KEY,
    order_number VARCHAR(40) NOT NULL UNIQUE,
    buyer_id UUID NOT NULL,
    checkout_id UUID NOT NULL UNIQUE,
    inventory_reservation_id UUID,
    order_status VARCHAR(32) NOT NULL,
    payment_status_ref VARCHAR(32),
    subtotal NUMERIC(19,2) NOT NULL,
    discount_total NUMERIC(19,2) NOT NULL,
    tax_total NUMERIC(19,2) NOT NULL,
    shipping_fee NUMERIC(19,2) NOT NULL,
    grand_total NUMERIC(19,2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    shipping_address_snapshot TEXT NOT NULL,
    refund_status VARCHAR(32),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE order_items (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    product_id UUID,
    sku VARCHAR(100),
    title_snapshot VARCHAR(500) NOT NULL,
    product_type VARCHAR(32) NOT NULL,
    refurbishment_grade VARCHAR(32),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(19,2) NOT NULL,
    line_total NUMERIC(19,2) NOT NULL
);

ALTER TABLE order_items
    ADD CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders(id);

CREATE TABLE order_status_history (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    from_status VARCHAR(32),
    to_status VARCHAR(32) NOT NULL,
    actor_id VARCHAR(100),
    actor_type VARCHAR(32) NOT NULL,
    reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE order_returns (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    status VARCHAR(32) NOT NULL,
    replacement_order_id UUID,
    refund_status VARCHAR(32),
    requested_by UUID NOT NULL,
    decided_by UUID,
    decision_reason VARCHAR(1000),
    requested_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    idempotency_key VARCHAR(100),
    UNIQUE(order_id, idempotency_key)
);

CREATE TABLE order_return_items (
    id UUID PRIMARY KEY,
    return_id UUID NOT NULL,
    order_item_id UUID NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0)
);

ALTER TABLE order_return_items
    ADD CONSTRAINT fk_return_items_return FOREIGN KEY (return_id) REFERENCES order_returns(id);
