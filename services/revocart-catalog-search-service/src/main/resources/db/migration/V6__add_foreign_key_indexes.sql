-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_product_attribute_values_attribute_id ON product_attribute_values (attribute_id);
CREATE INDEX IF NOT EXISTS idx_product_attribute_values_variant_id ON product_attribute_values (variant_id);
CREATE INDEX IF NOT EXISTS idx_product_media_variant_id ON product_media (variant_id);
