-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_inventory_devices_supplier_receipt_id ON inventory_devices (supplier_receipt_id);
CREATE INDEX IF NOT EXISTS idx_inventory_movements_from_warehouse_id ON inventory_movements (from_warehouse_id);
CREATE INDEX IF NOT EXISTS idx_inventory_movements_to_warehouse_id ON inventory_movements (to_warehouse_id);
CREATE INDEX IF NOT EXISTS idx_inventory_reservation_items_warehouse_id ON inventory_reservation_items (warehouse_id);
CREATE INDEX IF NOT EXISTS idx_inventory_stock_transfers_from_warehouse_id ON inventory_stock_transfers (from_warehouse_id);
CREATE INDEX IF NOT EXISTS idx_inventory_stock_transfers_to_warehouse_id ON inventory_stock_transfers (to_warehouse_id);
CREATE INDEX IF NOT EXISTS idx_supplier_stock_receipts_warehouse_id ON supplier_stock_receipts (warehouse_id);
