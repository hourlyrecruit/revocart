-- ============================================================================
-- revocart-reporting-service (revocart_reporting)
-- V4: CQRS read models (fact tables) fed only by Kafka events (Module 10, section 3).
--
-- Rules (docs/modules/module-10-reporting-and-analytics.md):
--   * never read another module's database; every number here comes from an event;
--   * operational estimates (OrderPlaced) and reconciled financials (PaymentCaptured,
--     RefundCompleted, PartnerPayoutRecorded) are stored in separate columns;
--   * every consumed event is de-duplicated through processed_events, so these tables
--     can be applied with simple "+ delta" upserts.
-- All timestamps are UTC (TIMESTAMPTZ); report_date columns hold the business day in the
-- configured report time zone (default Asia/Kolkata).
-- ============================================================================

-- ---- Sales -----------------------------------------------------------------
CREATE TABLE fact_daily_sales (
    report_date               DATE          NOT NULL,
    currency                  VARCHAR(3)    NOT NULL,
    orders_placed_count       INT           NOT NULL DEFAULT 0,
    gross_order_value         NUMERIC(16,2) NOT NULL DEFAULT 0,   -- operational (OrderPlaced)
    orders_cancelled_count    INT           NOT NULL DEFAULT 0,
    reconciled_captured_value NUMERIC(16,2) NOT NULL DEFAULT 0,   -- financial (PaymentCaptured)
    refunded_value            NUMERIC(16,2) NOT NULL DEFAULT 0,   -- financial (RefundCompleted)
    updated_at                TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT pk_fact_daily_sales PRIMARY KEY (report_date, currency)
);

CREATE TABLE fact_product_performance (
    report_date     DATE          NOT NULL,
    product_id      UUID          NOT NULL,
    condition_type  VARCHAR(20)   NOT NULL,
    category        VARCHAR(100)  NOT NULL DEFAULT 'UNKNOWN',
    units_sold      INT           NOT NULL DEFAULT 0,
    units_cancelled INT           NOT NULL DEFAULT 0,
    gross_revenue   NUMERIC(16,2) NOT NULL DEFAULT 0,
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT pk_fact_product_performance PRIMARY KEY (report_date, product_id, condition_type),
    CONSTRAINT ck_fact_product_performance_condition
        CHECK (condition_type IN ('NEW', 'USED', 'REFURBISHED', 'UNKNOWN'))
);

CREATE INDEX idx_fact_product_performance_date ON fact_product_performance (report_date);

-- ---- Inventory and refurbishment ------------------------------------------
-- One row per product per day on which something changed. available_quantity is state
-- (set by StockAvailabilityChanged), so "latest row at or before a date" is the stock on that date.
CREATE TABLE fact_inventory_snapshots (
    snapshot_date      DATE        NOT NULL,
    product_id         UUID        NOT NULL,
    available_quantity INT,                       -- NULL = no stock observation on that day (only a receipt)
    received_quantity  INT         NOT NULL DEFAULT 0,
    last_received_at   TIMESTAMPTZ,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_fact_inventory_snapshots PRIMARY KEY (snapshot_date, product_id)
);

CREATE INDEX idx_fact_inventory_snapshots_product ON fact_inventory_snapshots (product_id, snapshot_date DESC);

CREATE TABLE fact_refurbishment_metrics (
    metric_date           DATE        NOT NULL PRIMARY KEY,
    intake_count          INT         NOT NULL DEFAULT 0,
    quality_passed_count  INT         NOT NULL DEFAULT 0,
    quality_rejected_count INT        NOT NULL DEFAULT 0,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---- Procurement and partner settlement -----------------------------------
CREATE TABLE fact_procurement_partner_summary (
    partner_id             UUID          PRIMARY KEY,
    currency               VARCHAR(3)    NOT NULL DEFAULT 'INR',
    purchase_orders_count  INT           NOT NULL DEFAULT 0,
    ordered_units          INT           NOT NULL DEFAULT 0,
    goods_received_count   INT           NOT NULL DEFAULT 0,
    received_units         INT           NOT NULL DEFAULT 0,
    payable_value          NUMERIC(16,2) NOT NULL DEFAULT 0,   -- PurchaseOrderCreated
    paid_value             NUMERIC(16,2) NOT NULL DEFAULT 0,   -- PartnerPayoutRecorded
    approved_at            TIMESTAMPTZ,
    last_payout_at         TIMESTAMPTZ,
    updated_at             TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- ---- Repairs (grain: one row per repair job) -------------------------------
CREATE TABLE fact_repair_operations (
    repair_job_id     UUID         PRIMARY KEY,
    booked_at         TIMESTAMPTZ,
    status            VARCHAR(40)  NOT NULL,
    technician_id     UUID,
    estimate_decision VARCHAR(10),
    completed_at      TIMESTAMPTZ,
    cancelled_at      TIMESTAMPTZ,
    last_event_at     TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_fact_repair_estimate_decision CHECK (estimate_decision IN ('APPROVED', 'REJECTED'))
);

CREATE INDEX idx_fact_repair_operations_booked ON fact_repair_operations (booked_at);
CREATE INDEX idx_fact_repair_operations_technician ON fact_repair_operations (technician_id)
    WHERE technician_id IS NOT NULL;

-- ---- Customer support SLA (grain: one row per ticket) ----------------------
CREATE TABLE fact_support_sla_metrics (
    ticket_id   UUID         PRIMARY KEY,
    category    VARCHAR(100),
    priority    VARCHAR(20),
    status      VARCHAR(20)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    sla_due_at  TIMESTAMPTZ,
    escalated   BOOLEAN      NOT NULL DEFAULT FALSE,
    resolved_at TIMESTAMPTZ,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_fact_support_status CHECK (status IN ('OPEN', 'ESCALATED', 'RESOLVED'))
);

CREATE INDEX idx_fact_support_sla_created ON fact_support_sla_metrics (created_at);
CREATE INDEX idx_fact_support_sla_open ON fact_support_sla_metrics (status) WHERE status <> 'RESOLVED';
