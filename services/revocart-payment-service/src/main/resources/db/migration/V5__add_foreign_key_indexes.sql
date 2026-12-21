-- Indexes for foreign key columns that had none. Adds indexes only; no data changes.
CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_refund_id ON payment_audit_logs (refund_id);
