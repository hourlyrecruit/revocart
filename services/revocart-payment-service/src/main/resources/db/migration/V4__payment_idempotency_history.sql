-- Allow retries with the same idempotency key while keeping previous failed attempts.
-- The unique index prevented a new attempt from sharing a key with a FAILED row.
DROP INDEX IF EXISTS uq_purchase_payments_user_idempotency;

CREATE INDEX IF NOT EXISTS idx_purchase_payments_user_idempotency
    ON purchase_payments (user_id, idempotency_key, created_at DESC)
    WHERE idempotency_key IS NOT NULL;
