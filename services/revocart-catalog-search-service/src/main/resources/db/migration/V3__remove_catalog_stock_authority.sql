-- OD-08: Module 04 is the single source of truth for physical stock and availability.
-- Catalog keeps product master data only. The legacy counter is removed so no service can
-- accidentally treat catalog data as authoritative stock again.
ALTER TABLE catalog_products DROP COLUMN stock_quantity;
