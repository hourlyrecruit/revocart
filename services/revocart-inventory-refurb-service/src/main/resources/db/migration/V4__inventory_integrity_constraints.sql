-- Module 04: integrity constraints and indexes for the JPA-backed inventory implementation.
-- Supports serialized unit reservation links, quantity reservation lookups and store-scoped
-- availability queries without changing the M04 authoritative stock model (OD-08).

-- A serialized device may hold a reservation link only while RESERVED or SOLD. SOLD keeps
-- the link so a committed reservation can still be reversed and released consistently.
ALTER TABLE inventory_devices ADD CONSTRAINT chk_inventory_devices_reservation_link CHECK (
    (status = 'RESERVED' AND reserved_by_reservation_id IS NOT NULL AND reserved_at IS NOT NULL)
    OR
    (status = 'SOLD' AND (
        (reserved_by_reservation_id IS NULL AND reserved_at IS NULL)
        OR
        (reserved_by_reservation_id IS NOT NULL AND reserved_at IS NOT NULL)
    ))
    OR
    (status NOT IN ('RESERVED', 'SOLD')
        AND reserved_by_reservation_id IS NULL AND reserved_at IS NULL)
);

-- Reservation allocation for serialized devices scans available units for a product in
-- creation order, optionally scoped to a warehouse or store.
CREATE INDEX idx_inventory_devices_catalog_status_created
    ON inventory_devices (catalog_product_id, status, created_at ASC, id ASC);

-- Store-scoped availability counts filter by mapped warehouse and status.
CREATE INDEX idx_inventory_devices_warehouse_status
    ON inventory_devices (warehouse_id, status);

-- Quantity reservation allocation scans unreserved stock per product and variant.
CREATE INDEX idx_inventory_stock_product_variant_available
    ON inventory_stock_items (catalog_product_id, variant_key)
    WHERE on_hand_quantity > reserved_quantity;

-- Reservation commit and release resolve quantity reservation lines by stock item.
CREATE INDEX idx_inventory_reservation_items_stock
    ON inventory_reservation_items (stock_item_id)
    WHERE stock_item_id IS NOT NULL;

-- Stock movement audit lookups by device movement and stock item references are covered by
-- existing indexes; add a reference lookup for reservation-backed stock movements.
CREATE INDEX idx_inventory_stock_movements_reference_id
    ON inventory_stock_movements (reference_id)
    WHERE reference_id IS NOT NULL;
