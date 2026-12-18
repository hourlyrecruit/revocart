-- Store the product category name on cart items for per-category return policies.
ALTER TABLE cart_items ADD COLUMN IF NOT EXISTS category VARCHAR(100);