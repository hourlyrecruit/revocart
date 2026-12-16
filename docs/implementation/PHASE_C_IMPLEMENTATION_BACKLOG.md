# Phase C — Dependency-Aware Implementation Backlog

**Date:** 2026-12-16
**Scope:** RevoCart backend only — 2 infrastructure applications (`revocart-eureka`, `revocart-gateway`) and 9 active business modules (M01, M03–M10). M02 Partner Procurement is retired. No frontend/Admin UI exists in this repository.
**Status:** Planning and source implementation only. No Maven build, automated test, Testcontainers run, API test, or microservice startup has been executed in Phase C. All runtime/build status is **`NOT VERIFIED`**.
**Basis:** `README.md`; `docs/architecture/01`–`07`; `docs/modules/module-01` and `module-03`–`module-10`; `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; `docs/audit/EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md`; current source/config/migrations.

---

## 1. Purpose and Constraints

This backlog converts the approved expanded requirements into dependency-ordered implementation work packages. It does not resolve any `OPEN BUSINESS DECISION` and does not change business rules that are still undecided.

Non-negotiable constraints:

1. Database-per-service ownership. No service reads or writes another service's database, and no cross-service foreign keys or shared JPA entities are introduced.
2. Public roles remain strictly `ADMIN` and `BUYER`. No seller, partner, agent, supplier, warehouse-manager, or delivery-partner portal is introduced.
3. Acquisition submissions remain **product photos only**. Supporting documents, invoices, and identity documents are not required buyer uploads. Current `DOCUMENT`/PDF acceptance is a documented conflict, not a requirement.
4. The approved acquisition pricing model is face-to-face, with no online offer/counter-offer workflow. The existing online offer code is a documented conflict and is not extended.
5. No buyer notification inbox/read-unread is introduced. The existing inbox is a documented conflict and is not extended.
6. RevoCart owns inventory and sells only `NEW`/`REFURBISHED` products. `USED` is an intake condition, never a direct sale type.
7. API contracts, docs, and implementation stay synchronized. A status label is evidence of source/config presence only; it is not runtime verification.
8. Phase C does not execute builds, tests, Testcontainers, API tests, or services unless a later instruction explicitly permits it.
9. Pre-existing uncommitted work in the tree is preserved. No commits or pushes are made.

### 1.1 Evidence labels used in this backlog

| Label | Meaning |
|---|---|
| `BASELINE` | Implemented source baseline already exists; no Phase C coding required for the approved requirement unless a defect or expanded gap is listed. |
| `IMPLEMENTED` | Source implemented in Phase C; runtime/build remains `NOT VERIFIED`. |
| `READY` | Approved and unblocked; source implementation can begin now without resolving an open decision. |
| `BLOCKED` | A required business/technical choice is unresolved in OD-01..OD-13. No implementation should start. |
| `DEFERRED` | Approved and not blocked by an OD, but not implementation-ready because its contract/scope is not yet defined. |
| `NOT VERIFIED` | Source may exist, but no build/runtime/test evidence exists in Phase C. |

---

## 2. Dependency Order and Critical Path

```mermaid
flowchart TD
    C0[C0 Foundation and defect remediation] --> C1[C1 Identity and access]
    C1 --> C2[C2 Catalog and media]
    C2 --> C3[C3 Inventory, suppliers and stock authority]
    C3 --> C4[C4 Pricing, cart and checkout]
    C4 --> C5[C5 Orders and fulfillment]
    C5 --> C6[C6 Payments and settlement]
    C3 --> C7[C7 Operations and used-mobile acquisition]
    C6 --> C7
    C1 --> C8[C8 Support and notifications]
    C2 --> C8
    C7 --> C8
    C3 --> C9[C9 Reporting and analytics]
    C4 --> C9
    C5 --> C9
    C6 --> C9
    C7 --> C9
    C8 --> C9
    C10[C10 Cross-cutting API, security, data, observability, testing, deployment] -.-> C0
    C10 -.-> C1
    C10 -.-> C2
    C10 -.-> C3
    C10 -.-> C4
    C10 -.-> C5
    C10 -.-> C6
    C10 -.-> C7
    C10 -.-> C8
    C10 -.-> C9
```

### 2.1 Why this order

- **Identity first:** every admin/buyer operation depends on JWT claims, role checks, ownership isolation, and the permission model.
- **Catalog before inventory:** inventory needs catalog product identity; catalog product identity is the join key for availability and checkout. Stock authority itself lives in M04.
- **Inventory before checkout:** authoritative stock and reservation semantics must be decided before checkout can be made consistent.
- **Orders before payments:** payment confirmation drives order state; refunds and paid-cancellation behavior span both.
- **Operations after inventory/payments:** acquisition completion invokes inventory intake; payment recording invokes payments.
- **Support/notifications after identity and commerce:** notification recipients and lifecycle events come from identity, orders, payments, and operations.
- **Reporting last:** it aggregates owning-service statistics and therefore depends on stable internal contracts from all upstream services.
- **Cross-cutting work spans all phases:** error contracts, idempotency, service-to-service auth, audit/PII, observability, testing/CI, and deployment cannot be retrofitted safely at the end, but their policy choices are currently open.

---

## 3. Work Package Catalog

### 3.1 C0 — Foundation and defect remediation

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C0-01 | ARCH-15, RPT-01, RPT-02, RPT-08, D-04 | M10 reporting | None | `READY` | Source wiring defect: `ReportingService` injects `RestClient.Builder`, but no bean was found. Fix is an explicit builder bean; do not add timeouts/retries (OD-13) or change aggregation architecture (OD-12). |
| C0-02 | ARCH-11, OBS-01 | M03 catalog, gateway | C0-01 not required | `BLOCKED` | Elasticsearch is `CONFIGURED ONLY`; catalog health historically 503 due unused ES client/version mismatch. Choose implement search projection vs remove/disable the dependency (OD-12). |
| C0-03 | API-02, ARCH-14 | All services, gateway | None | `BLOCKED` | Uniform success/error contract, validation ownership, 404/400/409 mapping, placeholder route behavior (OD-13). |
| C0-04 | API-05, API-06, D-06 | M04, M05, M06, M07, M08, M09, M10 | C0-01 for M10 | `BLOCKED` | Internal-client timeouts/retries/circuit breakers and remote-call-in-transaction policy (OD-13/D-06). |
| C0-05 | TST-01..TST-09 | All modules | None | `BLOCKED` | Failsafe rollout, coverage, formatter, CI, branch protection, and test-depth decisions (OD-13). |
| C0-06 | ARCH-08, SEC-07, SEC-08, OBS-02..OBS-05 | All modules | None | `BLOCKED` | Config Server/secrets backend, Prometheus registry/stack, OTel, JSON logging (OD-12/OD-13). |

**C0 conclusion:** only **C0-01** is both approved and unblocked. It is the first coding task.

---

### 3.2 C1 — Identity and access (M01)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C1-01 | IDN-08, SEC-12 | M01 identity | C1-02 for permission semantics | `BLOCKED` | Super Admin representation/grant/bootstrap and interaction with last-admin guard (OD-04). |
| C1-02 | IDN-07, IDN-09, SEC-01, SEC-02 | M01; all admin endpoints | None | `BLOCKED` | Permission groups vs flat codes, Redis keys/TTL/invalidation, cross-service enforcement (OD-05). |
| C1-03 | IDN-16, SEC-04 | M01, gateway, all services | C1-02 | `BLOCKED` | Cross-service access-token invalidation/revocation strategy (OD-05). |
| C1-04 | IDN-10..IDN-13, SEC-07 | M01; OTP delivery | C1-05 | `BLOCKED` | MFA, password complexity/breach/history, failed-login lockout, reset policy (OD-06). |
| C1-05 | IDN-14, NOT-03 | M01, M09 | Provider decision | `BLOCKED` | Email/SMS provider, templates, OTP delivery, consent (OD-03/OD-12). |
| C1-06 | IDN-18, SEC-07, SEC-08 | M01, all services | C0-06 | `BLOCKED` | Production key storage/rotation, non-local fail-fast, secrets manager/Config Server (OD-12). |
| C1-07 | IDN-01..IDN-06, IDN-15, IDN-17, SEC-11 | M01 | None | `BASELINE` | Registration/OTP/login/JWT/refresh/logout, BCrypt, role consolidation, bootstrap, rate limits exist. Runtime `NOT VERIFIED`. |

---

### 3.3 C2 — Catalog, CMS and merchandising (M03)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C2-01 | CAT-04, CAT-05 | M03; M04/M05/M06 references | C2-02 media model optional | `BLOCKED` | Dynamic attribute/variant model, validation, pricing/stock per variant, cart/order compatibility (OD-11). |
| C2-02 | CAT-06, CAT-10, ARCH-12 | M03; shared storage | Storage decision | `BLOCKED` | Media library, multiple images, upload management, CMS/homepage/campaigns, MinIO/S3 usage (OD-11/OD-12). |
| C2-03 | CAT-07 | M03; M01 buyer identity; gateway | C2 baseline | `IMPLEMENTED` (source) / `NOT VERIFIED` | Minimal buyer-owned contract: `GET /api/v1/wishlist`, `POST /api/v1/wishlist/items`, `DELETE /api/v1/wishlist/items/{productId}`; active products only; unique user+product; no stock copy. Gateway route/security updated. |
| C2-04 | CAT-08 | M03; M06 delivered orders | C5-01 | `BLOCKED` | Verified-purchase, moderation, rating rules, delivered-order eligibility (OD-10/OD-11). |
| C2-05 | CAT-09 | M03; admin configuration | C2-01 | `BLOCKED` | Rule inputs/placement/admin configuration; no ML; no Admin UI in repository (OD-11). |
| C2-06 | CAT-11, INV-13, INV-17 | M03, M04, M08 | C3-02/C3-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` | Catalog stock removed; M04 availability combines serialized/quantity stock with optional `storeId`. Storefront store selector and checkout store routing/serviceability remain pending (OD-08 pending detail). |
| C2-07 | ARCH-11 | M03, local infra | C0-02 | `BLOCKED` | Elasticsearch-backed search vs PostgreSQL search; health-check conflict (OD-12). |
| C2-08 | CAT-01..CAT-03 | M03 | None | `BASELINE` | Product master, SQL search/filter/facets, admin/internal APIs, NEW/REFURBISHED enforcement, seeds exist. Runtime `NOT VERIFIED`. |

---

### 3.4 C3 — Inventory, refurbishment and suppliers (M04)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C3-01 | INV-10, INV-11, INV-12, PAY-09 | M04, M07 | C6 baseline | `BLOCKED` | Offline supplier master, PO/approval/receiving depth, supplier payments/reconciliation; no supplier portal (OD-09/OD-07). |
| C3-02 | INV-13, CAT-11 | M04, M08, M03 | C7 store master baseline | `IMPLEMENTED` (source) / `NOT VERIFIED` | `warehouses.location_type/store_id` maps M04 locations to M08 stores; availability/stock/reservation accept optional `storeId`. A `STORE` location can be created without a mapping and mapped/unmapped later. Storefront serviceability and checkout store selection are not approved. |
| C3-03 | INV-14, INV-17, CHK-11 | M04, M05, M03 | C4 checkout baseline | `IMPLEMENTED` (source) / `NOT VERIFIED` | M04 V3 quantity stock + reservations/expiry, M05 reserve/release, M06 commit/release; catalog stock removed. Expiry re-checks locked status so a concurrent commit is not reversed. Exact business TTL and payment-failure/late-payment rules remain configurable/pending. |
| C3-04 | INV-15 | M04, M09 | C8 notification channels | `IMPLEMENTED` (query) / `BLOCKED` (delivery) | Product/variant/location thresholds and low-stock query exist; recipients/channels blocked by OD-03. |
| C3-05 | INV-16 | M04 | C3-02 | `IMPLEMENTED` (source) / `NOT VERIFIED` | Immediate quantity transfer with OUT/IN movements and transfer document; serialized move remains single-device. Multi-step approval/authorization is not approved. |
| C3-06 | INV-08, ACQ-10, API-06, D-06 | M04, M08 | C7-06 | `BLOCKED` | Acquisition intake outbox/compensation and remote-call resilience (OD-13/D-06). |
| C3-07 | INV-01..INV-09 | M04 | None | `BASELINE` | Warehouses, device tracking, supplier receipt entry, inspection/quality/refurbishment/approval, availability, movement, idempotent intake exist. Runtime `NOT VERIFIED`. |

---

### 3.5 C4 — Pricing, cart and checkout (M05)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C4-01 | CHK-04, API-03 | M05, M06 | C0-03 | `BLOCKED` | Idempotency-key format/scope/retention/replay semantics (OD-13). |
| C4-02 | CHK-05 | M05 | C2-01 | `BLOCKED` | Dynamic pricing rules/ownership/admin management; gateway placeholders (OD-10). |
| C4-03 | CHK-06 | M05, M06 | C4-02 | `BLOCKED` | Coupons/discounts/cashback/promotions, stacking/eligibility/accounting (OD-10). |
| C4-04 | CHK-07, ORD-09 | M05, M06 | C5-05 | `BLOCKED` | GST rates, inclusive/exclusive rules, invoice linkage (OD-10). |
| C4-05 | CHK-08, CHK-09 | M05, M06, M08 | C3-02 | `BLOCKED` | Delivery/pickup, shipping zones/rates/subsidies/serviceability/pincode rules (OD-10). |
| C4-06 | CHK-10, PAY-07 | M05, M06, M07 | C5/C6 | `BLOCKED` | COD eligibility/limits/fulfillment/payment state (OD-07). |
| C4-07 | CHK-11, INV-17 | M05, M04, M03 | C3-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` | Checkout validates M04 availability and creates a row-locked reservation; no catalog stock decrement. TTL/payment-failure policy and checkout store routing remain pending. |
| C4-08 | CHK-03, API-06, D-06 | M05, M03, M06 | C0-04 | `BLOCKED` | Remove remote I/O from DB transaction or add approved outbox/compensation (OD-13/D-06). |
| C4-09 | CHK-01..CHK-03 | M05 | None | `BASELINE` | Cart CRUD, preview with flat shipping, reservation-based order placement and release on order-create failure exist. Runtime `NOT VERIFIED`. |

---

### 3.6 C5 — Orders and fulfillment (M06)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C5-01 | ORD-05, PAY-05 | M06, M07 | C6-02 | `BLOCKED` | Paid-order cancellation, refunds/voids/credit notes and payment-state consistency (OD-07). |
| C5-02 | ORD-06 | M06, M05, M08 | C4-05 | `BLOCKED` | Delivery/pickup fulfillment modes and rules (OD-10). |
| C5-03 | ORD-07, API-07 | M06, gateway | Provider decision | `BLOCKED` | Courier/shipping assignment/tracking/webhooks/labels/signature verification (OD-10). |
| C5-04 | ORD-08 | M06, M04, M07 | C5-01 | `BLOCKED` | Returns/exchanges/warranty eligibility/inspection/restocking/refund/credit notes (OD-10). |
| C5-05 | ORD-09 | M06, M07, M10 | C4-04 | `BLOCKED` | GST invoices/e-invoicing/credit notes/numbering/PDF (OD-10). |
| C5-06 | ORD-10, NOT-03..NOT-06 | M06, M09 | C1-05/C8-02 | `BLOCKED` | Email/SMS/templates/delivery logs/retries/escalation (OD-03/OD-12). |
| C5-07 | ORD-01..ORD-04, ORD-10 | M06 | None | `BASELINE` | Order creation/snapshots/history, owner cancel, admin transitions, payment-confirmed, in-app notifications, and reservation commit/release exist. Runtime `NOT VERIFIED`. |

---

### 3.7 C6 — Payments and settlement (M07)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C6-01 | PAY-03, PAY-04, PAY-10, SEC-09 | M07, M06, gateway | Provider decision | `BLOCKED` | Razorpay flow/methods/order binding/credentials/webhooks/signature/idempotency/PCI scope (OD-07). |
| C6-02 | PAY-05, ORD-05 | M07, M06 | C6-01 for PSP refunds | `BLOCKED` | Refund/void/partial/credit-note process and paid-cancellation behavior (OD-07). |
| C6-03 | PAY-06, RPT-05 | M07, M10 | C6-01/C6-02 | `BLOCKED` | PSP/bank/payout/supplier reconciliation and settlement reporting (OD-07/OD-10). |
| C6-04 | PAY-07, CHK-10 | M07, M05, M06 | C4-06 | `BLOCKED` | COD payment/fulfillment state (OD-07). |
| C6-05 | PAY-08, ACQ-08 | M07, M08 | Provider decision | `BLOCKED` | Real customer payout execution, KYC/tax withholding, retries/status (OD-07). |
| C6-06 | PAY-09, INV-12 | M07, M04 | C3-01 | `BLOCKED` | Supplier payment recording/reconciliation (OD-07/OD-09). |
| C6-07 | PAY-01, PAY-02, PAY-11 | M07 | None | `BASELINE` | Simulated purchase payments, direct selling-payment recording, buyer/admin visibility, stats exist. Runtime `NOT VERIFIED`. Simulation/direct recording is not production payment functionality. |

---

### 3.8 C7 — Operations and used-mobile acquisition (M08)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C7-01 | ACQ-02, ACQ-03, ACQ-04, SEC-06, D-01 | M08, storage | Storage/provider decision | `BLOCKED` | Enforce product-photos-only (reject `DOCUMENT`/PDF), private S3, content validation/malware scanning/encryption/signed URLs/retention (OD-02/OD-12). |
| C7-02 | ACQ-07, ACQ-08, ACQ-09, BM-06, D-02 | M08, M07, M09 | C6 baseline | `BLOCKED` | Remove/disable online offer/accept/decline and redesign collection/payment gates for face-to-face pricing (OD-01). |
| C7-03 | ACQ-11, SEC-05 | M08 | C7-02 | `BLOCKED` | Completed acquisition and child-record immutability, correction process, retention (OD-13). |
| C7-04 | OPS-01, OPS-02, ACQ-05 | M08 | None | `BLOCKED` | Slot capacity/locking, booking race conditions, storefront serviceability, home-visit rules, cancellation/no-show (OD-08 pending detail/OD-10). M04 store-location mapping exists separately and does not change booking behavior. |
| C7-05 | ACQ-12, OPS-02 | M08 | C7-02 | `BLOCKED` | `VISIT_RESCHEDULED` has no incoming transition; reschedule/status semantics depend on face-to-face flow (OD-01/OD-10). |
| C7-06 | ACQ-10, INV-08, API-06, D-06 | M08, M04 | C3-06 | `BLOCKED` | Completion→inventory intake outbox/compensation and remote-call resilience (OD-13/D-06). |
| C7-07 | ACQ-13, ACQ-14, NOT-02 | M08, M09 | C8-01/C8-02 | `BLOCKED` | Customer notification experience and no-inbox exclusion (OD-03). |
| C7-08 | ACQ-01, ACQ-04, ACQ-05, ACQ-06, ACQ-08, ACQ-10, ACQ-12, ACQ-13, ACQ-15, OPS-01, OPS-02, OPS-04 | M08 | None | `BASELINE` | Submission, appointments, inspection, collection, payment recording, completion/intake, history/messages/audit, stats exist. Online-offer and upload conflicts remain. Runtime `NOT VERIFIED`. |

---

### 3.9 C8 — Support and notifications (M09)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C8-01 | BM-07, NOT-02, ACQ-14, D-03 | M09, gateway | None | `BLOCKED` | Remove/deprecate buyer notification inbox/read-unread or approve exception; decide remaining customer notification experience (OD-03). |
| C8-02 | NOT-03..NOT-06, IDN-14 | M09, M01 | Provider decision | `BLOCKED` | Email/SMS providers, templates/preferences, delivery logs/status/attempts/errors, retries/DLT/escalation, admin alerts (OD-03/OD-12). |
| C8-03 | SUP-02 | M09, storage | Storage policy | `BLOCKED` | Support attachments: scope, storage, access control, retention (OD-02/OD-11/OD-12). |
| C8-04 | SUP-03, SUP-04 | M09 | None | `BLOCKED` | SLA/priority/assignment/queue routing and support status-history model (OD-13). |
| C8-05 | NOT-07, API-07 | M09, gateway | Provider decision | `BLOCKED` | Notification provider webhook handler/signature verification/idempotency (OD-03/OD-13). |
| C8-06 | SUP-01, NOT-01 | M09 | None | `BASELINE` | Buyer/admin tickets, messages, internal notes, status updates, in-app notifications, internal stats exist. Runtime `NOT VERIFIED`. Inbox conflict remains. |

---

### 3.10 C9 — Reporting and analytics (M10)

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C9-01 | ARCH-15, RPT-01, RPT-02, RPT-08, D-04 | M10 | None | `READY` | Explicit `RestClient.Builder` bean, matching the existing injected constructor. No business/architecture change. |
| C9-02 | API-10 | M10 | C0-04 | `BLOCKED` | Reporting client timeouts/retries/circuit breakers/caching (OD-12/OD-13). |
| C9-03 | RPT-03 | M10, all stats owners | C9-01 + stable stats contracts | `BLOCKED` | Live aggregation vs CQRS/read models, historical trends, date filters, saved reports (OD-12/OD-13). |
| C9-04 | RPT-04 | M10, storage | C9-03 | `BLOCKED` | Scheduled report generation/export/download formats, authorization, audit (OD-13). |
| C9-05 | RPT-05, PAY-06 | M10, M06, M07, M04 | C5-05/C6-03 | `BLOCKED` | GST/finance/reconciliation/supplier/payout reporting (OD-07/OD-10/OD-12). |
| C9-06 | RPT-06 | M10, M01 | C1-02 | `BLOCKED` | Report access audit and fine-grained report permissions (OD-05/OD-13). |
| C9-07 | RPT-07 | M10, M09 | C8-02 | `BLOCKED` | Email/SMS/delivery metrics; depends on notification delivery implementation (OD-03/OD-12). |
| C9-08 | RPT-01, RPT-02, RPT-08, TST-04 | M10 | C9-01 | `NOT VERIFIED` | Startup/context/health verification requires a future approved execution phase; no build/test/run in Phase C. |

---

### 3.11 C10 — Cross-cutting API, security, data, observability, testing, deployment

| WP | Requirements | Affected services | Depends on | Status | Blocker / note |
|---|---|---|---|---|---|
| C10-01 | API-02 | All services, gateway | None | `BLOCKED` | Uniform success/error envelopes, validation ownership, framework error mappings, placeholder routes (OD-13). |
| C10-02 | API-03, PAY-10, CHK-04 | All mutating APIs | C10-01 | `BLOCKED` | General idempotency store/filter/header/replay semantics (OD-13). |
| C10-03 | SEC-03, ARCH-04, D-05 | All services, gateway | None | `BLOCKED` | Service-to-service auth: mTLS/workload identity/token rotation vs shared static token (OD-12). |
| C10-04 | SEC-04, SEC-05, SEC-07, ACQ-11 | All services | None | `BLOCKED` | Unified/tamper-evident audit, PII encryption/masking/retention/erasure/export, completed acquisition immutability (OD-13). |
| C10-05 | OBS-02..OBS-05 | All services, local infra | None | `BLOCKED` | Prometheus registry/stack/dashboards/alerts, OTel tracing, JSON logging (OD-13). |
| C10-06 | TST-01..TST-09 | All modules | None | `BLOCKED` | Failsafe rollout, business-flow/contract/security/negative tests, JaCoCo, GitHub Actions, branch protection, Google Java Format (OD-13). |
| C10-07 | ARCH-10, ARCH-16 | All modules, deployment | None | `BLOCKED` | Dockerfiles, production/staging profiles, IaC/manifests, backups/DR, TLS/reverse proxy (OD-13). |
| C10-08 | ARCH-05, ARCH-06, API-08, API-09, D-08 | All services | None | `BLOCKED` | Kafka domain-event rollout, topics/schemas/envelopes, outbox per service, idempotent consumers, replay/DLT (OD-12). |
| C10-09 | ARCH-08, SEC-08 | All modules | None | `BLOCKED` | Config Server backend/secrets/bootstrap/profiles (OD-12). |
| C10-10 | SEC-10 | Gateway, all services | None | `BLOCKED` | CORS least privilege, trusted proxy/XFF, TLS, Swagger/actuator exposure, direct-port controls (OD-13). |
| C10-11 | ARCH-14 | Gateway, all services | C10-01 | `BLOCKED` | Placeholder routes currently return downstream 500; fix error mapping or remove placeholders (OD-13). |
| C10-12 | API-05, D-06 | All internal clients | C10-03 | `BLOCKED` | Timeouts/retries/backoff/circuit breakers and remote-I/O transaction policy (OD-13). |
| C10-13 | SEC-01, SEC-02, SEC-11, SEC-12 | Gateway, all services | C1-02 | `BASELINE` | JWT validation, header stripping/injection, owner isolation, internal-token checks, rate limits, last-admin guard exist. Runtime `NOT VERIFIED`. |

---

## 4. Unblocked Implementation Queue

| Order | WP | Requirement(s) | Why it is unblocked | Source change |
|---|---|---|---|---|
| 1 | C0-01 / C9-01 | ARCH-15, RPT-01, RPT-02, RPT-08 (D-04) | The missing `RestClient.Builder` is a source wiring defect, not a business rule. The fix does not select the open reporting architecture (live aggregation vs read models), timeouts/retries policy, or export scope. | Add an explicit `RestClient.Builder` bean in reporting config. |
| 2 | C2-06, C3-02..C3-05, C4-07, C5 reservation integration | CAT-11, INV-13..INV-17, CHK-11, CHK-03, ORD-02/ORD-03 | OD-08 direction was approved on 2026-12-16: M04 becomes the stock authority with both inventory models, store mapping, reservations and transfers. | Catalog V3 stock removal; M04 V3 stock/reservations/transfers; M05/M06 reservation integration. Details: `docs/implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md`. |
| 3 | C2-03 | CAT-07 | Approved requirement with no OD; a minimal buyer-owned backend contract is defined in M03 and does not conflict with any open decision. | Catalog V4 `wishlist_items`; `WishlistService`, `WishlistController`; gateway route/security. Details: `docs/modules/module-03-product-catalog-and-search.md`. |

**Unblocked work status:** `C0-01`, `C2-03`, `C2-06`, `C3-02`..`C3-05`, `C4-07`, `C5` reservation integration are source-implemented. All runtime status remains `NOT VERIFIED`. Remaining expanded work packages are OD-blocked, as listed in Section 5; the remaining OD-08 details stay configurable/pending.

**Remaining OD-08 details** (business TTL, payment-failure/late-payment rules, store routing/serviceability, transfer approvals, low-stock channels, non-seed backfill) stay `BLOCKED`/configurable and are listed in `docs/architecture/01-architecture-overview-and-service-reconciliation.md` §7.1. Other than those, no expanded functional requirement is immediately codeable without an OD decision. The `BASELINE` items exist already; their remaining gaps are the `BLOCKED` work packages above.

---

## 5. Blocked Work by Open Decision

| Decision | Blocked work packages | Affected services | Requirements awaiting decision |
|---|---|---|---|
| OD-01 / D-02 | C7-02, C7-03, C7-05, C7-07 | M08, M07, M09 | BM-06, ACQ-07..ACQ-09, ACQ-11..ACQ-14 |
| OD-02 / D-01 | C7-01, C8-03 | M08, M09, storage | ACQ-02..ACQ-04, SEC-06, SUP-02 |
| OD-03 / D-03 | C7-07, C8-01, C8-02, C8-05, C5-06, C9-07 | M08, M09, M06, M10 | BM-07, ACQ-13/ACQ-14, NOT-02..NOT-07, ORD-10 |
| OD-04 | C1-01 | M01 | IDN-08, SEC-12 |
| OD-05 | C1-02, C1-03, C9-06, C10-13 | M01, gateway, M10 | IDN-07, IDN-09, IDN-16, RPT-06, SEC-01, SEC-02 |
| OD-06 | C1-04 | M01 | IDN-10..IDN-13, SEC-07 |
| OD-07 / D-07 | C3-01, C4-06, C5-01, C5-04, C5-05, C6-01..C6-06, C9-05 | M04, M05, M06, M07, M10 | PAY-03..PAY-10, ORD-05..ORD-09, CHK-10, INV-12, ACQ-08, SEC-09, RPT-05 |
| OD-08 (direction approved 2026-12-16; source implemented) | Remaining blocked/pending: C7-04 (booking slot race/serviceability) and the pending OD-08 details (business TTL, payment-failure rules, checkout store routing, transfer approvals, low-stock channels, backfill) | M03, M04, M05, M06, M08 | OPS-01/02, ACQ-05; configurable details tracked in `01` §7.1 |
| OD-09 | C3-01, C6-06 | M04, M07 | BM-05, INV-10..INV-12, PAY-09 |
| OD-10 | C4-02..C4-05, C5-02..C5-05, C7-04, C7-05 | M05, M06, M08 | CHK-05..CHK-09, ORD-06..ORD-09, CAT-08, OPS-02, ACQ-05 |
| OD-11 | C2-01, C2-02, C2-04, C2-05, C8-03 | M03, M09 | CAT-04..CAT-06, CAT-08..CAT-10, SUP-02 |
| OD-12 / D-04/D-05/D-08 | C0-02, C0-06, C1-05, C1-06, C8-02, C8-05, C9-02..C9-05, C9-07, C10-03, C10-08, C10-09 | All | ARCH-05..ARCH-08, ARCH-11/ARCH-12, ARCH-15, IDN-18, NOT-03..NOT-06, API-08..API-10, RPT-01..RPT-05, SEC-08, OBS-02..OBS-05 |
| OD-13 | C0-03..C0-05, C3-06, C4-01, C4-08, C7-03, C7-06, C9-02..C9-04, C9-06, C10-01, C10-02, C10-05..C10-07, C10-10, C10-11, C10-12 | All | API-01..API-10, SEC-04..SEC-10, TST-01..TST-09, OBS-01..OBS-06, ARCH-10/ARCH-14/ARCH-16, INV-17, CHK-04, PAY-10, ACQ-11/ACQ-12, SUP-03/SUP-04 |

---

## 6. Cross-Service Dependency Matrix

| Work package | Upstream dependency | Downstream consumers | Contract risk |
|---|---|---|---|
| C1 Identity | None | All services, gateway | JWT claims/roles/permissions/revocation are consumed everywhere. |
| C2 Catalog | C1 identity for admin actor context | M04, M05, M06, M10 | Product IDs/SKUs/prices/stock are referenced by inventory, cart, orders, reporting. |
| C3 Inventory | C2 catalog product identity; storage for media | M05, M06, M07, M08, M10 | Availability/stock authority and acquisition intake affect checkout and reporting. |
| C4 Checkout | C2 catalog, C3 stock, M06 order creation | M06, M07, M10 | Order payload, M04 reservation reference, checkout idempotency. |
| C5 Orders | C4 checkout, C2 catalog, M09 notifications | M07 payments, M09, M10 | Order status/amounts drive payment, reservation commit/release and notifications. |
| C6 Payments | C5 orders; PSP provider decision | M06, M08, M10 | Payment state/refund/webhook contracts affect order and payout behavior. |
| C7 Operations | C3 inventory, C6 payments, M09 notifications | M04, M07, M09, M10 | Acquisition completion/intake and selling-payment recording. |
| C8 Support/notifications | C1 identity; all lifecycle producers | M06, M07, M08, M10 | Internal notification payload and recipient semantics. |
| C9 Reporting | Stable internal stats endpoints from all services | Admin consumers only | Section availability/degradation and stats field names. |
| C10 Cross-cutting | None | All | Error/idempotency/auth/audit/observability policies affect every API. |

---

## 7. First Coding Task

### C0-01 / C9-01 — Reporting service startup wiring

- **Problem:** `ReportingService` requires a `RestClient.Builder` constructor argument, but no application bean/config was found. Historical prior-audit evidence recorded `UnsatisfiedDependencyException` and port 8090 never listening; that evidence is historical, not re-verified.
- **Change:** Add a small `@Configuration` class in `com.revocart.reporting.config` exposing `RestClient.Builder` via `RestClient.builder()`.
- **Why this is safe:** It supplies the missing dependency only. It does not alter the reporting aggregation model, endpoints, section payloads, timeouts, retries, or external integrations. It does not resolve OD-12/OD-13 architecture or resilience choices.
- **Requirements addressed at source level:** ARCH-15, RPT-01, RPT-02, RPT-08; deviation D-04.
- **Static acceptance criteria:** The new class has valid imports/types by inspection; static inspection of Spring Boot 4.1.3 `RestClientAutoConfiguration` confirms its builder bean is `@ConditionalOnMissingBean`, so the explicit bean does not create a duplicate; the existing constructor can resolve the dependency; no code path changes. Compilation and startup remain `NOT VERIFIED`.
- **Out of scope:** Running Maven/tests/Testcontainers/services; adding timeouts/retries; changing reporting endpoints/contracts; resolving OD-12/OD-13; fixing catalog health, API error contracts, payments, acquisition conflicts, or notification inbox.
- **Status after change:** Source change `IMPLEMENTED`; runtime `NOT VERIFIED`.

---

## 8. Phase C Work Log

| Date | WP | Files changed | Notes | Verification |
|---|---|---|---|---|
| 2026-12-16 | Planning | `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md` (new); `docs/implementation/PHASE_C_WORK_LOG.md` (new) | Backlog, dependency order, blockers, first task, running work log | Static review only; `NOT VERIFIED` |
| 2026-12-16 | C0-01 / C9-01 | `services/revocart-reporting-service/src/main/java/com/revocart/reporting/config/RestClientConfig.java` (new); `docs/modules/module-10-reporting-and-analytics.md`; `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; `docs/architecture/01`, `03`–`07` status references; `README.md` doc index/status note; `docs/implementation/PHASE_C_WORK_LOG.md` | Explicit `RestClient.Builder` bean; no timeouts/retries or architecture change | Source-level only; `NOT VERIFIED` |
| 2026-12-16 | C2-06 / C3-02..C3-05 / C4-07 / C5-07 | Catalog V3 migration/service/controller; M04 V3 migration, `InventoryStockService`, `InventoryService`, controllers, expiry job/application config; M05 `InventoryInternalClient`/`CartCheckoutService`; M06 V3 migration/`InventoryInternalClient`/`OrderService`; `docs/implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md`; architecture `01`–`07`; module docs `03`–`08`; traceability; `README.md`; `PHASE_C_WORK_LOG.md` | OD-08 approved direction: M04 becomes the single stock authority (serialized + quantity), catalog stock removed, store-to-location mapping, concurrency-safe reservations with configurable expiry, transfers, low-stock query, movement audit. Remaining business TTL/payment-failure/store-routing/transfer-approval/notification-channel details stay pending. | Source-level only; no build/test/migration/runtime execution; `NOT VERIFIED` |
| 2026-12-16 | C3-02..C3-05 layered M04 | M04 entities/repositories/mappers/DTOs, service interfaces + `service/impl` implementations, controllers with `@Valid`, test source update, `V4__inventory_integrity_constraints.sql`; module-04/M04 plan/architecture `01`/`03`/`05`/traceability/work log | Replaced layer scaffolding with real JPA implementation for OD-08; preserved API contracts and concurrency guards; counts now 30 migrations / 44 tables. | Source-level only; no build/test/migration/runtime execution; `NOT VERIFIED` |
| 2026-12-16 | OD-08 completion + C2-03 | M04 `InventoryStockService` expiry status guard; M04 `InventoryService` store-location create/map/unmap; Catalog `V4__wishlist.sql`, `WishlistService`, `WishlistController`; gateway route/security; module/architecture/traceability/backlog/work-log docs | Expiry re-checks locked status so a concurrent commit is not reversed; STORE locations may be created unmapped and unmapped with null `storeId`; buyer wishlist implemented with minimal contract. | Source-level only; no build/test/migration/runtime execution; `NOT VERIFIED` |

---

## 9. Definition of Done for a Phase C Work Package

A work package is complete only when all of the following are true, subject to the Phase C constraints:

1. Source, migration, configuration, and dependency changes are implemented consistently with the owning service.
2. Public/internal API contracts and OpenAPI annotations are updated where applicable.
3. Architecture, module, ERD, sequence, and traceability docs reflect the new source state.
4. Tests are authored or updated where required by the approved testing scope — but **not executed** in Phase C unless explicitly approved.
5. Evidence labels distinguish source presence (`IMPLEMENTED`) from runtime verification (`NOT VERIFIED`).
6. No `OPEN BUSINESS DECISION` is resolved implicitly or unilaterally.
7. Working-tree changes are recorded, and unrelated pre-existing changes remain untouched.

---

## 10. Requirement Coverage Index

| Requirement group | Coverage |
|---|---|
| BM-01..BM-07 | Baseline model; BM-05 supplier depth in C3-01; BM-06 acquisition conflicts in C7-01/C7-02/C7-03; BM-07 exclusions in C8-01/C7-02 |
| ARCH-01..ARCH-16 | Baseline ARCH-01..04/07/09/13; ARCH-05/06/08/10/11/12/14/15/16 in C0-01/C0-02/C0-06/C9-01..C9-05/C10-07..C10-11 |
| IDN-01..IDN-18 | Baseline IDN-01..06/15/17; IDN-07..14/16/18 in C1-01..C1-06 |
| CAT-01..CAT-11 | Baseline CAT-01..03; CAT-07 source implemented (C2-03); CAT-04..06/08..11 in C2-01/C2-02/C2-04..C2-07 |
| INV-01..INV-17 | Baseline INV-01..09; INV-10..17 in C3-01..C3-05; INV-08 consistency in C3-06 |
| CHK-01..CHK-11 | Baseline CHK-01..03; CHK-04..11 in C4-01..C4-08 |
| ORD-01..ORD-10 | Baseline ORD-01..04/10; ORD-05..09 in C5-01..C5-05; notification delivery in C5-06 |
| PAY-01..PAY-11 | Baseline PAY-01/02/11; PAY-03..10 in C6-01..C6-06 |
| OPS-01..OPS-04 | Baseline OPS-01/02/04; concurrency/serviceability in C7-04; OPS-03 in C10-11/OD-13 |
| ACQ-01..ACQ-15 | Baseline ACQ-01/04/05/06/08/10/12/13/15; conflicts/gaps in C7-01..C7-07 |
| SUP-01..SUP-04, NOT-01..NOT-07 | Baseline SUP-01/NOT-01; SUP-02 in C8-03; SUP-03/04 in C8-04; NOT-02 in C8-01; NOT-03..07 in C8-02/C8-05 |
| RPT-01..RPT-08 | Baseline RPT-01/02 source; RPT-08 startup fix C0-01/C9-01; RPT-03..07 in C9-02..C9-07; verification C9-08 |
| SEC-01..SEC-12 | Baseline SEC-01/02/11/12; SEC-03 in C10-03; SEC-04/05/07 in C10-04; SEC-06 in C7-01; SEC-08 in C1-06/C10-09; SEC-09 in C6-01; SEC-10 in C10-10 |
| API-01..API-10 | Baseline API-01/04; API-02 in C0-03/C10-01; API-03 in C10-02; API-05 in C0-04/C10-12; API-06 in C3-06/C4-08/C7-06; API-07 in C5-03/C8-05; API-08/09 in C10-08; API-10 in C9-02 |
| OBS-01..OBS-06 | Baseline OBS-01/06; OBS-02..05 in C10-05 |
| TST-01..TST-09 | Baseline TST-01/02 partial; TST-03..09 in C10-06; C9-08 covers reporting startup verification |

---

## 11. Next Steps After C0-01

1. Record the source change and update module/traceability status without claiming runtime verification.
2. Re-read the affected reporting tests to confirm the bean does not require test changes (static review only).
3. Defer all OD-blocked work packages until the corresponding decision is approved.
4. CAT-07 wishlist is source implemented with a minimal buyer-owned contract; continue with other independently approved work where contracts are defined, and keep OD-blocked work packages pending.
5. Keep the work log current for every file created or modified in Phase C.

---

## 11.5 OD Decision Resolution Documents (2026-12-16)

- `docs/implementation/OD_DECISION_REGISTER.md` — full register of OD-01..OD-13 with definitions, options, recommendations, impact, dependencies, and approval status.
- `docs/implementation/OD_APPROVAL_SUMMARY.md` — concise approval table, grouping, and approval order.
- `docs/implementation/OD_IMPLEMENTATION_MAPPING.md` — execution plan mapping each OD to requirements, modules, files, entities, migrations, APIs, REST/Kafka, security, and docs.

No OD decision is marked `APPROVED` in these documents. Recommendations remain `RECOMMENDED` pending explicit user approval.

## 12. Continuation Status — 2026-12-16

Status labels are source-level only; build/tests/migrations/runtime remain `NOT VERIFIED`.

| WP / area | Status | Source evidence |
|---|---|---|
| C6 Payments (Razorpay/COD/refunds/webhooks/idempotency/audit/reconciliation) | `IMPLEMENTED` (source) / `NOT VERIFIED` | M07 V3 migration, `RazorpayClient/Properties`, `PaymentService`, payment controllers, refund internal API, config/gateway |
| C8 Support/notifications (returns, warranty, templates, preferences, delivery retries/escalation) | `IMPLEMENTED` (source) / `NOT VERIFIED` | M09 V3 migration, `ReturnsService`, `WarrantyService`, `NotificationService`, `NotificationDeliveryService`, controllers; buyer inbox controller removed |
| C4 Pricing/checkout (GST/tax, coupons, promotions, shipping zones/rates/quotes, pickup, idempotent checkout, M04 availability) | `IMPLEMENTED` (source) / `NOT VERIFIED` | M05 V3 migration, `PricingService`, `CartCheckoutService` |
| C5 Orders/fulfillment (shipments, partial cancel/refund coordination, GST invoices/credit/debit notes, cancellation, GST reports) | `IMPLEMENTED` (source) / `NOT VERIFIED` | M06 V4 migration, `FulfillmentService`, `InvoiceService`, `OrderService` updates |
| C9 Reporting (business reports, snapshots, PDF/XLSX exports) | `IMPLEMENTED` (source) / `NOT VERIFIED` | M10 V2 migration, `BusinessReportService`, `ReportExportService` |
| C3-01 Supplier procurement | `IMPLEMENTED` (source) / `NOT VERIFIED` | M08 V5 migration, `SupplierProcurementService`, `SupplierProcurementController`, M04 internal supplier-stock endpoint |
| C7 M08 media/homepage/courier/checklists/photo-only/explicit intake/corrections/reporting | `IMPLEMENTED` (source, except live courier polling and face-to-face/offer conflict) / `NOT VERIFIED` | M08 V5 migration, `MediaContentService`, `CourierService`, `InspectionChecklistService`, `AcquisitionUploadService`, `SellingRequestService`, `AcquisitionReportService`, controllers |
| C2-01/C2-05/C2-02 catalog attributes, variants, media, extended filters, recommendations | `IMPLEMENTED` (source) / `NOT VERIFIED`; store availability/delivery/pickup filters `NOT IMPLEMENTED` | M03 V5 migration, `CatalogExtService`, `CatalogExtController` |
| C1 Identity remaining (OD-04/05/06) | `NOT IMPLEMENTED` / `BLOCKED` | No new M01 group/MFA/password/export code in this turn |
| C10-08 Kafka rollout across M03–M10 | `NOT IMPLEMENTED` / `BLOCKED` (OD-12/OD-13) | Existing only: M01 outbox relay + StaffOffboarded consumer |
| C3 pending OD-08 details | `BLOCKED` | TTL, late payment, payment-failure edges, store serviceability, transfer approval, low-stock recipients, backfill |

**Still blocked/partial:** M01 expanded identity, Kafka rollout, live courier integration (provider API contract/credentials), M03 stock-aware filters (serviceability contract), M08 face-to-face versus online-offer flow confirmation, and all runtime/build verification.

## 13. M03 Layered Architecture Refactor (2026-12-16)

Status: `IMPLEMENTED` (source) / `NOT VERIFIED`.

- Layered JdbcTemplate architecture established for M03 (Catalog): DTOs, repositories, mappers, service interfaces + impls.
- Entities/JPA not used (JdbcTemplate retained by decision); no new Flyway migrations.
- Build/tests/migrations/runtime remain `NOT VERIFIED`.

## 14. M05 Layered Architecture Refactor (2026-12-16)

Status: `IMPLEMENTED` (source) / `NOT VERIFIED`.

- Layered JdbcTemplate architecture established for M05 (Pricing & Checkout): DTOs, repositories, mappers, service interfaces + impls.
- No new Flyway migrations; existing schemas preserved.
- Build/tests/migrations/runtime remain `NOT VERIFIED`.

## 15. M03 Entity Layer Decision (2026-12-16)

- M03 remains JdbcTemplate-based by design; no JPA entities created (would be unused duplicates).
- `entity/` package intentionally contains only package-info.java.
- Layer status: Entity = NOT APPLICABLE (JDBC-based); DTO/Repository/Mapper/Service/Controller = IMPLEMENTED (source).
- Build/tests/migrations/runtime remain `NOT VERIFIED`.
