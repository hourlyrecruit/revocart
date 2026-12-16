-- OD-08: orders reference the Module 04 inventory reservation created at checkout.
-- Reservation state itself stays authoritative in M04; M06 stores only the opaque reference.
ALTER TABLE orders ADD COLUMN reservation_reference VARCHAR(64);

CREATE UNIQUE INDEX uq_orders_reservation_reference
    ON orders (reservation_reference)
    WHERE reservation_reference IS NOT NULL;
