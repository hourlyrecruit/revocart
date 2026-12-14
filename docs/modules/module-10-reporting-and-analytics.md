# Module 10 — Reporting, Analytics & Platform Administration

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 5 — Platform Intelligence  
**Reconciled Proposed Service(s):** #18 Reporting and Analytics Service (`revocart-reporting-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 10 provides RevoCart's operational and executive analytics layer using event-driven read models (CQRS projections) and controlled reporting pipelines:
- Sales and revenue dashboards & reports (distinguishing operational order estimates from reconciled financial figures).
- Product and category sales performance.
- Inventory, refurbishment throughput, and stock movement/aging reports.
- Procurement & partner supply performance reports.
- Partner settlement & payout reporting.
- Repair turnaround & technician/workforce operational metrics.
- Customer support SLA, backlog, and resolution metrics.
- Scheduled report generation & asynchronous export (CSV/PDF stored in private S3).

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream (Events)** | **M01–M09** | Consumes domain events from all business modules via Kafka to maintain analytical read models |
| **Upstream (Batch/Controlled)** | Approved Data Pipelines / Read APIs | Controlled backfill/reconciliation feeds where initial projection catch-up is required |
| **External** | **Amazon S3** (Private Bucket) | Stores generated scheduled/exported report files with short-lived signed download URLs |
| **External** | **M09** Notification (optional) | Notifies admins when scheduled or large async report exports finish |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **No Direct Cross-Database Queries:** Reporting **must never** execute direct SQL queries against operational PostgreSQL databases of M01–M09. All reporting data is built from Kafka events, dedicated read models, or approved controlled data pipelines.
2. **Operational Estimates vs. Reconciled Financials:** Reports must explicitly distinguish operational order totals (`OrderPlaced`) from gateway-reconciled financial figures (`PaymentCaptured`, `RefundCompleted`, `PartnerPayoutRecorded`).
3. **No Transactional Mutations:** Module 10 never modifies operational business state in M01–M09.
4. **Strict Permission Control:** Financial, partner settlement, and PII-linked reports must be strictly permission-gated (`ADMIN` / authorized roles only).

---

## 2. Domain Model & Read-Model Projection Architecture

### 2.1 Asynchronous Report Generation Lifecycle (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: Admin requests export or cron schedule fires
    REQUESTED --> GENERATING: Worker claims job
    GENERATING --> COMPLETED: File written to private S3
    GENERATING --> FAILED: Query/export error
    COMPLETED --> EXPIRED: S3 retention TTL elapsed
```

### 2.2 CQRS Read-Model Principles

- **Idempotent Projections:** Every Kafka consumer updates aggregate/fact read-model tables inside `@Transactional` alongside `processed_events` so duplicate events never double-count revenue, units sold, or repair counts.
- **Reconciliation Tagging:** Revenue projections maintain `gross_ordered_amount` (from `OrderPlaced`) separately from `reconciled_captured_amount` and `refunded_amount` (from M07 `PaymentCaptured` / `RefundCompleted`).

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

**Database / Schema Ownership:** `revocart_reporting` (analytical read models & report job metadata owned exclusively by M10).

### 3.1 ER Diagram

```mermaid
erDiagram
    report_definitions ||--o{ report_schedules : "scheduled_by"
    report_definitions ||--o{ generated_report_jobs : "produces"

    fact_daily_sales ||--o{ fact_product_performance : "breaks_down"

    report_definitions {
        uuid id PK
        varchar report_code UK
        varchar title
        varchar required_permission
        boolean active
    }
    generated_report_jobs {
        uuid id PK
        uuid definition_id FK
        uuid requested_by_admin_id
        jsonb filter_params
        varchar export_format
        varchar status
        varchar s3_object_key
        timestamptz completed_at
    }
    fact_daily_sales {
        date report_date PK
        varchar currency PK
        int orders_placed_count
        numeric gross_order_value
        numeric reconciled_captured_value
        numeric refunded_value
        int orders_cancelled_count
    }
```

### 3.2 Key Read-Model & Metadata Tables

| Category | Table | Key Columns & Purpose |
|---|---|---|
| **Sales Read Model** | `fact_daily_sales`, `fact_product_performance` | Daily order counts, gross order totals vs. reconciled captured/refunded totals, category/product/type (`NEW` vs `REFURBISHED`) breakdown. |
| **Supply & Inventory** | `fact_inventory_snapshots`, `fact_refurbishment_metrics`, `fact_procurement_partner_summary` | Stock health, `USED` intake-to-`REFURBISHED` conversion & rejection rates, PO receiving accuracy, partner settlement totals. |
| **Operations** | `fact_repair_operations`, `fact_support_sla_metrics` | Repair volume, estimate approval rate, average turnaround time, technician workload, ticket SLA compliance & backlog. |
| **Report Jobs** | `report_definitions`, `report_schedules`, `generated_report_jobs` | Report catalog, cron schedules, async export status (`202 Accepted`), filter snapshots, private S3 key (`s3_object_key`). |
| **Infra** | `processed_events` | Ensures every consumed domain event is projected at most once. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_reporting_metadata_and_jobs.sql` — Report definitions, schedules, generated jobs, `processed_events`.
- `V2__init_sales_and_inventory_read_models.sql` — Sales, product, inventory, procurement, and refurbishment fact tables.
- `V3__init_operations_read_models.sql` — Repair, workforce, and customer support SLA fact tables.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/analytics/sales/summary` | `ADMIN` (`ANALYTICS_SALES_READ`) | No | Query daily/range sales KPIs (showing both operational and reconciled figures). |
| `GET` | `/api/v1/admin/analytics/inventory/summary` | `ADMIN` (`ANALYTICS_INVENTORY_READ`) | No | Query stock levels, refurbishment yield, and aging indicators. |
| `GET` | `/api/v1/admin/analytics/repairs/summary` | `ADMIN` (`ANALYTICS_REPAIR_READ`) | No | Query repair SLA, turnaround, and technician assignment metrics. |
| `GET` | `/api/v1/admin/analytics/support/summary` | `ADMIN` (`ANALYTICS_SUPPORT_READ`) | No | Query ticket backlog, resolution time, and SLA breach counts. |
| `GET` | `/api/v1/admin/analytics/partners/{partnerId}/settlement-summary` | `ADMIN` (`ANALYTICS_FINANCE_READ`) | No | Query partner PO payables vs. recorded payouts. |
| `POST` | `/api/v1/admin/reports/exports` | `ADMIN` (`REPORT_EXPORT` + report-specific permission) | `Idempotency-Key` | Request async CSV/PDF report generation (`202 Accepted`). |
| `GET` | `/api/v1/admin/reports/exports/{jobId}` | `ADMIN` (requester or `REPORT_READ`) | No | Check export job status and retrieve short-lived signed S3 download URL when `COMPLETED`. |

### 4.2 Key DTO (`PROPOSED — REQUIRES APPROVAL`)

**`SalesSummaryResponse`:**
```json
{
  "fromDate": "2026-12-01",
  "toDate": "2026-12-14",
  "currency": "INR",
  "operationalMetrics": {
    "ordersPlacedCount": 1240,
    "grossOrderValue": 34500000.00,
    "ordersCancelledCount": 42
  },
  "reconciledFinancialMetrics": {
    "capturedPaymentValue": 33100000.00,
    "refundedValue": 850000.00,
    "netReconciledRevenue": 32250000.00
  }
}
```

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Consumed:**
  - `OrderPlaced`, `OrderCancelled` (M06)
  - `PaymentCaptured`, `RefundCompleted`, `PartnerPayoutRecorded` (M07)
  - `PurchaseOrderCreated`, `GoodsReceived`, `PartnerApproved` (M02)
  - `InventoryReceived`, `StockAvailabilityChanged`, `QualityCheckPassed`, `QualityCheckRejected` (M04)
  - `RepairBooked`, `RepairStatusChanged`, `TechnicianAssigned` (M08)
  - `SupportTicketCreated`, `SupportTicketEscalated`, `SupportTicketResolved` (M09)
- **Events Produced:**
  - `ScheduledReportGenerated` (`revocart.reporting.export.v1` `PROPOSED`) -> Optional consumption by M09 to notify requesting admin.

---

## 6. Security, Data Privacy & Failure Recovery

- **Least-Privilege Financial & PII Access:** Separate granular permissions (`ANALYTICS_FINANCE_READ`, `ANALYTICS_SALES_READ`, `ANALYTICS_OPERATIONS_READ`) prevent operational staff from viewing sensitive partner settlement or financial reconciliation data.
- **Export Security:** Generated report files reside in private S3 buckets with short-lived pre-signed download URLs and explicit expiry cleanup; every export generation and download is audited.
- **Replay & Rebuild:** Because M10 maintains read models from domain events, out-of-sync projections can be truncated and rebuilt from Kafka retention or controlled snapshot pipelines (`OPEN DECISION` on retention/backfill tooling).

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Replaying `OrderPlaced` and `PaymentCaptured` events yields identical daily aggregates (`processed_events` deduplication verified).
- `SalesSummaryResponse` accurately separates `grossOrderValue` from `capturedPaymentValue` when an order is placed but payment is still pending/failed.
- Non-finance `ADMIN` without `ANALYTICS_FINANCE_READ` receives `403 Forbidden` on partner settlement reports.
- Export job writes file to private S3/MinIO and returns time-bounded signed URL.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Analytical Store Scaling | Whether PostgreSQL read-model tables suffice initially vs. dedicated OLAP/warehouse (e.g., AWS Redshift / Athena) at scale. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Export Formats & Retention | Supported export formats (CSV, XLSX, PDF) and S3 retention TTL for generated report files. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Partner Self-Service Reports | Whether approved `PARTNER` users get read-only access to their own supply/settlement reports via M02 or M10. |
| `PROPOSED — REQUIRES APPROVAL` | CQRS Read-Model Design | Event-driven PostgreSQL fact tables (`fact_*`) enforcing strict isolation from operational module DBs. |
