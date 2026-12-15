ALTER TABLE order_items
    ADD COLUMN discount_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00;
