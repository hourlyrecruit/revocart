-- ============================================================================
-- revocart-reporting-service (revocart_reporting)
-- V2: align infrastructure tables with the platform standard (docs/architecture/03).
--
--  1. outbox_events: Module 10 produces ScheduledReportGenerated, and every module
--     that publishes to Kafka must own an outbox table (doc 03, section 1.2).
--     DDL mirrors revocart-identity-service so the relay logic is identical.
--  2. processed_events: the standard key is (event_id, consumer_group), not
--     event_id alone. V1 is left untouched (Flyway checksums); this is an
--     additive, backward-compatible change. Existing rows get the service's group.
-- ============================================================================

CREATE TABLE outbox_events (
                               id           UUID         PRIMARY KEY,
                               aggregate_id VARCHAR(64)  NOT NULL,
                               event_type   VARCHAR(100) NOT NULL,
                               topic        VARCHAR(150) NOT NULL,
                               payload      TEXT         NOT NULL,
                               status       VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
                               retry_count  INT          NOT NULL DEFAULT 0,
                               created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
                               published_at TIMESTAMPTZ,
                               CONSTRAINT chk_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED'))
);

CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);

ALTER TABLE processed_events
    ADD COLUMN consumer_group VARCHAR(100) NOT NULL DEFAULT 'revocart-reporting-service';

ALTER TABLE processed_events DROP CONSTRAINT processed_events_pkey;
ALTER TABLE processed_events ADD PRIMARY KEY (event_id, consumer_group);

-- The default only back-fills pre-existing rows; every new insert must name its group.
ALTER TABLE processed_events ALTER COLUMN consumer_group DROP DEFAULT;