-- Module 07: Widen payment status for PAID_PENDING_CONFIRMATION and allow stored webhook outcomes.

ALTER TABLE purchase_payments
    ALTER COLUMN status TYPE VARCHAR(30);

ALTER TABLE payment_webhook_events
    DROP CONSTRAINT IF EXISTS payment_webhook_events_processing_status_check;

ALTER TABLE payment_webhook_events
    ADD CONSTRAINT payment_webhook_events_processing_status_check
    CHECK (processing_status IN ('PROCESSED', 'IGNORED', 'FAILED', 'ALREADY_PROCESSED',
                                  'PAYMENT_CONFIRMED', 'PAYMENT_FAILED', 'REFUND_UPDATED', 'REFUND_FAILED'));
