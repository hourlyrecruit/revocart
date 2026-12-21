-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_acquisition_inspections_checklist_id ON acquisition_inspections (checklist_id);
CREATE INDEX IF NOT EXISTS idx_banners_image_media_id ON banners (image_media_id);
CREATE INDEX IF NOT EXISTS idx_courier_service_regions_courier_id ON courier_service_regions (courier_id);
CREATE INDEX IF NOT EXISTS idx_homepage_section_items_banner_id ON homepage_section_items (banner_id);
CREATE INDEX IF NOT EXISTS idx_homepage_section_items_campaign_id ON homepage_section_items (campaign_id);
CREATE INDEX IF NOT EXISTS idx_homepage_section_items_media_id ON homepage_section_items (media_id);
CREATE INDEX IF NOT EXISTS idx_homepage_section_items_section_id ON homepage_section_items (section_id);
CREATE INDEX IF NOT EXISTS idx_purchase_order_items_purchase_order_id ON purchase_order_items (purchase_order_id);
CREATE INDEX IF NOT EXISTS idx_purchase_order_receipt_items_purchase_order_item_id ON purchase_order_receipt_items (purchase_order_item_id);
CREATE INDEX IF NOT EXISTS idx_purchase_order_receipt_items_receipt_id ON purchase_order_receipt_items (receipt_id);
CREATE INDEX IF NOT EXISTS idx_purchase_order_receipts_purchase_order_id ON purchase_order_receipts (purchase_order_id);
CREATE INDEX IF NOT EXISTS idx_purchase_orders_supplier_id ON purchase_orders (supplier_id);
CREATE INDEX IF NOT EXISTS idx_supplier_payments_purchase_order_id ON supplier_payments (purchase_order_id);
CREATE INDEX IF NOT EXISTS idx_supplier_payments_supplier_id ON supplier_payments (supplier_id);
