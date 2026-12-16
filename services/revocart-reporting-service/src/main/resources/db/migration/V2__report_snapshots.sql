-- Module 10: Persisted report snapshots for dashboard/report history.

CREATE TABLE IF NOT EXISTS report_snapshots (
    id              UUID PRIMARY KEY,
    report_type     VARCHAR(60)  NOT NULL,
    filters         TEXT,
    payload         TEXT         NOT NULL,
    generated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_report_snapshots_type ON report_snapshots (report_type, generated_at DESC);
