-- Module 03: Customer wishlist (CAT-07).
-- A BUYER saves active catalog products. The product master stays owned here;
-- stock availability stays authoritative in M04 and is not copied into this table.

CREATE TABLE wishlist_items (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL,
    product_id UUID        NOT NULL REFERENCES catalog_products (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_wishlist_items_user_product UNIQUE (user_id, product_id)
);

CREATE INDEX idx_wishlist_items_user ON wishlist_items (user_id, created_at DESC);
CREATE INDEX idx_wishlist_items_product ON wishlist_items (product_id);
