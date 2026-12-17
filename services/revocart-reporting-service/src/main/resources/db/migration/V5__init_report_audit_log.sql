-- ============================================================================
-- revocart-reporting-service (revocart_reporting)
-- V5: audit trail for report exports (Module 10, section 6: "every export generation and
-- download must be audited"). Append-only; actor_id is an opaque identity-service user ID.
-- ============================================================================

CREATE TABLE report_audit_log (
    id             UUID         PRIMARY KEY,
    job_id         UUID,
    action         VARCHAR(40)  NOT NULL,
    actor_id       UUID,
    correlation_id VARCHAR(100),
    detail         VARCHAR(500),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_report_audit_log_job ON report_audit_log (job_id);
CREATE INDEX idx_report_audit_log_created ON report_audit_log (created_at DESC);
