-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_return_items_policy_id ON return_items (policy_id);
CREATE INDEX IF NOT EXISTS idx_returns_policy_id ON returns (policy_id);
CREATE INDEX IF NOT EXISTS idx_warranty_claims_entitlement_id ON warranty_claims (entitlement_id);
CREATE INDEX IF NOT EXISTS idx_warranty_entitlements_policy_id ON warranty_entitlements (policy_id);
