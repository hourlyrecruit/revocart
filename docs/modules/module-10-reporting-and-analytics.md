# Module 10 - Reporting & Analytics

**Service:** `services/revocart-reporting-service` (`revocart-reporting-service`, port `8090`)
**Database:** `revocart_reporting` (no business-domain tables; stateless aggregation)
**Status:** `PARTIALLY IMPLEMENTED` — implemented source baseline (uncommitted). The prior audit recorded a runtime startup blocker (missing `RestClient.Builder` bean); a source-level wiring fix was applied in Phase C (explicit builder bean), but fresh execution is **`NOT VERIFIED`**. Expanded reporting requirements (scheduled exports, historical trends, date filters, event-driven read models) are `PLANNED`.
**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Reporting ERD note](../architecture/05-service-erds.md#9-m10-reporting--revocart_reporting) · [Reporting Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#6-reporting-aggregation-and-section-degradation) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Admin-only read-only analytics/reporting aggregation over owning-service internal statistics endpoints (`IMPLEMENTED` source; runtime `NOT VERIFIED`).
- Owns no business data and duplicates no tables; `revocart_reporting` has only Flyway `V1__initial_schema.sql` (`SELECT 1`). Each section reflects live owning-service views.
- Graceful degradation: if a downstream service is unavailable or errors, that section returns `available=false` with error details while overview continues with `degraded=true` (`IMPLEMENTED` source; runtime `NOT VERIFIED`).
- **Expanded scope not implemented:** CQRS/event-driven read models, scheduled report generation/export/download, historical trend storage, configurable date ranges/filters, saved reports, GST/financial reports, CSV/PDF/Excel output (`PLANNED`, OD-12/OD-13).

---

## 2. Implemented API Surface (`ROLE_ADMIN`, `/api/v1/admin`) — runtime `NOT VERIFIED`

- `GET /analytics/overview` and `GET /reports/overview` — aggregate overview across customers, catalog, inventory, orders, payments, acquisitions, support, notifications; returns `generatedAt`, `degraded`, sections map; sections unavailable become `available=false` with error details.
- `GET /analytics/customers` -> identity `GET /internal/v1/identity/stats`
- `GET /analytics/catalog` -> catalog `GET /internal/v1/catalog/stats`
- `GET /analytics/inventory` -> inventory `GET /internal/v1/inventory/stats`
- `GET /analytics/orders` -> orders `GET /internal/v1/orders/stats`
- `GET /analytics/payments` -> payments `GET /internal/v1/payments/stats`
- `GET /analytics/acquisitions` -> operations `GET /internal/v1/selling-requests/stats`
- `GET /analytics/support` -> support `GET /internal/v1/support/stats`
- `GET /analytics/notifications` -> support `GET /internal/v1/notifications/stats`
- All endpoints require `ROLE_ADMIN` at controller class/method level and `/api/v1/admin/**` matcher; `BUYER` receives 403. Gateway routes `/api/v1/admin/analytics/**`, `/api/v1/admin/reports/**`.
- No inbound internal endpoints; no persistence layer tables.

---

## 3. Configuration & Integration

- `ReportingService` constructor injects `RestClient.Builder` (supplied by `RestClientConfig`) and builds 7 clients (identity, catalog, inventory, order, payment, operations, support) with base URLs configurable via `REVOCART_IDENTITY_URL`, `REVOCART_CATALOG_URL`, `REVOCART_INVENTORY_URL`, `REVOCART_ORDER_URL`, `REVOCART_PAYMENT_URL`, `REVOCART_OPERATIONS_URL`, `REVOCART_SUPPORT_URL`; sends `X-Internal-Token` (`REVOCART_INTERNAL_TOKEN`, default local token).
- `fetch` catches `RestClientResponseException` (client/response errors) and `ResourceAccessException`/`RestClientException` per section; returns `Section(available=false, error...)` without failing overall response.
- YAML also contains `revocart.storage.*` MinIO placeholders and an `ObjectStorageProperties` config class, but no MinIO SDK/storage use is implemented.
- **Startup wiring (fixed at source level 2026-12-16; runtime `NOT VERIFIED`):** prior-audit evidence (historical) recorded `UnsatisfiedDependencyException` because no `RestClient.Builder` bean existed; port 8090 never listened and gateway `/api/v1/admin/analytics/overview` returned 503. Phase C added `RestClientConfig` with an explicit `RestClient.Builder` bean. This is a wiring repair only; timeouts/retries/circuit breakers and the live-aggregation-vs-read-model architecture remain open (OD-12/OD-13). No build or runtime verification was performed.

---

## 4. Security & Data Protection

- Admin-only via `@PreAuthorize("hasRole('ADMIN')")` and `/api/v1/admin/**`; internal stats calls use shared static `X-Internal-Token`; no fine-grained analytics permission codes enforced (legacy `ANALYTICS_*`/`REPORT_*` seeds exist in identity V3 only) — `PLANNED`, OD-05.
- No business data stored; responses contain aggregate counts/amounts from owning services (may include customer/order/payment aggregates). No PII fields duplicated in reporting DB.
- No export endpoints/Audit trail for report access; `REPORT_EXPORT`/`REPORT_READ` permission seeds unused.

---

## 5. Limitations / Open Business Decisions

- **OD-12 (`OPEN BUSINESS DECISION`):** reporting architecture — live internal stats aggregation vs event-driven read models/Kafka projections; resilience (timeouts/retries/circuit breakers/caching); Elasticsearch/Kafka integration boundaries. The missing-builder startup defect is repaired at source level, but this does not select the architecture.
- **OD-13 (`OPEN BUSINESS DECISION`):** report endpoints contract/error behavior, scheduled exports/download formats, historical trend storage/date filters, access audit, tests/CI (historical 8 tests; fresh execution **`NOT VERIFIED`**).
- **OD-10 (`OPEN BUSINESS DECISION`):** finance/GST reporting scope and reconciliation with payments/supplier data.
- **Status:** `PARTIALLY IMPLEMENTED`; expanded reporting capabilities `PLANNED`. Phase C applied only the source-level startup wiring fix; no other reporting behavior was changed.
