-- Add category to order_items so returns can resolve per-category policies.
ALTER TABLE order_items ADD COLUMN IF NOT EXISTS category VARCHAR(100);