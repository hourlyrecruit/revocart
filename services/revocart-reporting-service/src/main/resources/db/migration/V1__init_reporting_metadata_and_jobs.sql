-- ============================================================================
-- revocart-reporting-service (revocart_reporting)
-- V1: report catalog, schedules, async export jobs, and event de-duplication.
-- ============================================================================

-- Catalog of reports an admin can run or export.
CREATE TABLE report_definitions (
                                    id                  UUID         PRIMARY KEY,
                                    report_code         VARCHAR(100) NOT NULL,
                                    title               VARCHAR(200) NOT NULL,
                                    required_permission VARCHAR(100) NOT NULL,
                                    active              BOOLEAN      NOT NULL DEFAULT TRUE,
                                    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                    CONSTRAINT uq_report_definitions_code UNIQUE (report_code)
);

-- Cron-driven generation of a report.
CREATE TABLE report_schedules (
                                  id                  UUID         PRIMARY KEY,
                                  definition_id       UUID         NOT NULL,
                                  cron_expression     VARCHAR(100) NOT NULL,
                                  export_format       VARCHAR(20)  NOT NULL,
                                  filter_params       JSONB        NOT NULL DEFAULT '{}'::jsonb,
                                  active              BOOLEAN      NOT NULL DEFAULT TRUE,
                                  last_run_at         TIMESTAMPTZ,
                                  created_by_admin_id UUID         NOT NULL,
                                  created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                  updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                  CONSTRAINT fk_report_schedules_definition
                                      FOREIGN KEY (definition_id) REFERENCES report_definitions (id)
);

CREATE INDEX idx_report_schedules_definition ON report_schedules (definition_id);
CREATE INDEX idx_report_schedules_active ON report_schedules (active) WHERE active;

-- One row per export request (manual or scheduled).
-- Lifecycle: REQUESTED -> GENERATING -> COMPLETED | FAILED; COMPLETED -> EXPIRED.
CREATE TABLE generated_report_jobs (
                                       id                    UUID         PRIMARY KEY,
                                       definition_id         UUID         NOT NULL,
                                       schedule_id           UUID,
                                       requested_by_admin_id UUID         NOT NULL,
                                       idempotency_key       VARCHAR(100),
                                       filter_params         JSONB        NOT NULL DEFAULT '{}'::jsonb,
                                       export_format         VARCHAR(20)  NOT NULL,
                                       status                VARCHAR(20)  NOT NULL DEFAULT 'REQUESTED',
                                       s3_object_key         VARCHAR(500),
                                       error_message         VARCHAR(1000),
                                       requested_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                       started_at            TIMESTAMPTZ,
                                       completed_at          TIMESTAMPTZ,
                                       expires_at            TIMESTAMPTZ,
                                       CONSTRAINT fk_generated_report_jobs_definition
                                           FOREIGN KEY (definition_id) REFERENCES report_definitions (id),
                                       CONSTRAINT fk_generated_report_jobs_schedule
                                           FOREIGN KEY (schedule_id) REFERENCES report_schedules (id),
                                       CONSTRAINT ck_generated_report_jobs_status
                                           CHECK (status IN ('REQUESTED', 'GENERATING', 'COMPLETED', 'FAILED', 'EXPIRED')),
                                       CONSTRAINT ck_generated_report_jobs_completed
                                           CHECK (status <> 'COMPLETED' OR (s3_object_key IS NOT NULL AND completed_at IS NOT NULL))
);

-- A retried POST with the same Idempotency-Key must return the same job.
CREATE UNIQUE INDEX uq_generated_report_jobs_idempotency
    ON generated_report_jobs (requested_by_admin_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX idx_generated_report_jobs_status ON generated_report_jobs (status);
CREATE INDEX idx_generated_report_jobs_requester
    ON generated_report_jobs (requested_by_admin_id, requested_at DESC);
CREATE INDEX idx_generated_report_jobs_definition ON generated_report_jobs (definition_id);

-- Every consumed Kafka event is recorded here in the same transaction as its
-- projection, so a replay never double-counts.
CREATE TABLE processed_events (
                                  event_id     UUID         PRIMARY KEY,
                                  event_type   VARCHAR(100) NOT NULL,
                                  processed_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);