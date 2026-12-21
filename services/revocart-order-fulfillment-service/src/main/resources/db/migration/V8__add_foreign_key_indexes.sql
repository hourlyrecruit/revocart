-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_gst_credit_notes_invoice_id ON gst_credit_notes (invoice_id);
CREATE INDEX IF NOT EXISTS idx_gst_debit_notes_invoice_id ON gst_debit_notes (invoice_id);
CREATE INDEX IF NOT EXISTS idx_gst_invoice_items_invoice_id ON gst_invoice_items (invoice_id);
CREATE INDEX IF NOT EXISTS idx_order_cancellation_items_cancellation_id ON order_cancellation_items (cancellation_id);
CREATE INDEX IF NOT EXISTS idx_order_cancellation_items_order_item_id ON order_cancellation_items (order_item_id);
CREATE INDEX IF NOT EXISTS idx_order_cancellations_order_id ON order_cancellations (order_id);
CREATE INDEX IF NOT EXISTS idx_order_shipment_items_order_item_id ON order_shipment_items (order_item_id);
