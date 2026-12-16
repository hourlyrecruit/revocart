-- Add retry tracking for transactional outbox publishing.
-- Existing PENDING rows remain eligible because next_retry_at is NULL.

ALTER TABLE outbox_events
    ADD COLUMN next_retry_at TIMESTAMPTZ,
    ADD COLUMN last_error TEXT,
    ADD COLUMN failed_at TIMESTAMPTZ;

CREATE INDEX idx_outbox_events_pending_retry
    ON outbox_events (status, next_retry_at, created_at);