# Expanded Requirements — Phase A Static Audit Archive

**Audit date:** 2026-12-15
**Repository:** `D:\Office Projects\revocart` (branch `main`, uncommitted working tree)
**Document type:** Archived Phase A static, read-only audit report supporting the approved Phase B documentation-only update.
**Fresh execution status:** **`NOT VERIFIED`**. No automated tests, Maven builds, Testcontainers, API tests, or microservices were executed in Phase A or Phase B. All runtime/build statements attributed to the prior audit are **historical evidence only**. See `docs/audit/COMPLETE_BACKEND_AUDIT.md`, `docs/audit/TESTING_AND_VERIFICATION.md`, and `docs/audit/PRODUCTION_READINESS.md`.

**Protected reference documents (read-only, unchanged):** `docs/architecture/Plan RevoCart.md`, `docs/architecture/RevoCart business workflow .pdf`, `docs/development/JWT-KEY-MANAGEMENT.md`, `docs/development/KAFKA-CONSUMER-RELIABILITY.md`, `docs/development/KAFKA-OUTBOX-RECOVERY.md`, `docs/development/KAFKA-OUTBOX-RETRY.md`.

---

## 1. Audit Scope & Constraints

### 1.1 Scope

- RevoCart backend monorepo: 2 infrastructure applications (`revocart-eureka`, `revocart-gateway`) and 9 active business modules (M01 Identity, M03 Catalog/Search, M04 Inventory/Refurb, M05 Pricing/Checkout, M06 Orders/Fulfillment, M07 Payment, M08 Operations, M09 Support/Notifications, M10 Reporting). M02 Partner Procurement is retired.
- Expanded approved business and technical requirements beyond the original baseline: single-retailer model, `ADMIN`/`BUYER` roles only, used-mobile acquisition with product-photos-only uploads / face-to-face pricing / no online offer / immutable completed records, no buyer notification inbox, expanded identity/security controls, dynamic catalog/variants/CMS/wishlist/reviews/recommendations, expanded inventory/suppliers/store availability/reservations/low-stock/transfers, coupons/discounts/shipping/COD/returns/invoices/GST, Razorpay/payouts/reconciliation, courier/shipping, email/SMS/templates/logs/retries/escalation, reporting, unified audit, Config Server/Kafka/observability, CI/testing/formatting standards.
- Evidence review of source code, controllers, services, clients, configuration (`application*.yml`), Flyway migrations, POMs, Docker Compose, tests, and existing audit/architecture/module documents.

### 1.2 Constraints

- **Documentation-only outcome:** Phase A was static and read-only; Phase B applies documentation changes only. No Java source, DTO, entity, database schema, Flyway migration, application configuration, dependency, Docker file, CI/CD, port, or Git state was modified by either phase.
- **Conflicts are not resolved:** Every conflict/gap is recorded as `OPEN BUSINESS DECISION` (D/OD register) or an evidence status label. Existing behavior is not changed.
- **Acquisition uploads are product photos only:** Approved buyer upload scope is **product photos only**. Supporting documents, invoices, or identity documents are **not** documented as required buyer uploads. Current code accepting `DOCUMENT`/PDF is a conflict, not a requirement.
- **Execution not run:** No builds, tests, Testcontainers, API tests, or services were executed; fresh status is `NOT VERIFIED`. Historical prior-audit results are not presented as fresh verification.
- **Protected documents preserved exactly.**
- **Working tree preserved:** No commits, pushes, reverts, or edits to unrelated pre-existing uncommitted source/config/test changes. Pre-Phase-B `git status` baseline recorded 224 uncommitted paths on `main`.
- **No convenience claims:** Planned / configured-only / selected / partially implemented capabilities are labeled explicitly and not described as complete.

### 1.3 Repository identity baseline

| Item | Baseline observed |
|---|---|
| Maven reactor modules | 11 (2 infrastructure + 9 services); Maven Wrapper present |
| Backend persistence | 9 PostgreSQL databases provisioned in `docker/postgres/init-databases.sql`; 25 Flyway migrations; 37 tables across 8 DBs; reporting owns 0 business tables |
| Public roles | Strictly `ADMIN` / `BUYER` (`PublicRole`; identity V8 removes `PARTNER`) |
| Local infrastructure | `docker/docker-compose.yml`: PostgreSQL (5433), Kafka (9092), Redis (6379), MinIO (9000/9001), Elasticsearch (9200) |
| Automation assets | 73 test Java files (55 `*Test.java`, 18 `*IT.java`); no `.github` CI; no Dockerfiles; no JaCoCo; no Google Java Format; no Prometheus registry dependency; no Grafana/OTel/JSON logging config; no Config Server |
| Frontend/Admin UI | None in this repository |

---

## 2. Method & Evidence Sources

### 2.1 Method

1. **Static repository inspection only** in Phase A: read controllers, services, repositories/JdbcTemplate queries, internal `RestClient` clients, security configs, gateway filters/routes, Flyway SQL, POMs, YAML configuration, `.env.example`, Compose file, test sources, and prior audit/architecture/module documentation.
2. **Requirement-by-requirement mapping** of the expanded approved requirements to repository evidence, assigning evidence status labels: `IMPLEMENTED`, `PARTIALLY IMPLEMENTED`, `CONFIGURED ONLY`, `PLANNED`, `SELECTED`, `UNDER CONSIDERATION`, `NOT VERIFIED`, `OPEN BUSINESS DECISION`.
3. **Cross-check of prior audit evidence** (complete backend audit, API inventory, database architecture, inter-service communication, Kafka usage, payment gateway, production readiness, security, technology stack, testing/verification) as **historical only**.
4. **Conflict identification** for behavior that contradicts approved expanded requirements; recorded as `OPEN BUSINESS DECISION` without source changes.
5. **Traceability design** for a centralized requirement matrix and documentation update plan.

### 2.2 Evidence sources by area

| Area | Primary repository evidence |
|---|---|
| Build/module layout/tooling | Root `pom.xml`, module `pom.xml` files, `mvnw`/`mvnw.cmd`, `.mvn/`, absence of `.github/`, Dockerfiles, formatting/coverage plugins |
| Gateway/Eureka | `infrastructure/revocart-gateway/src/main/java/**`, `infrastructure/revocart-gateway/src/main/resources/application.yml`, `infrastructure/revocart-eureka/**` |
| Identity/security | `services/revocart-identity-service/src/main/java/com/revocart/identity/**`, `src/main/resources/application*.yml`, migrations `V1`-`V8`, `AdminLockoutGuard`, `AuthRateLimiter`, `JwtTokenProvider`, `AccountStateTokenValidator`, outbox/consumer code, Failsafe ITs |
| Catalog | `services/revocart-catalog-search-service/**`, migration `V2__catalog_products.sql`, `CatalogService`, controllers, YAML/ES config |
| Inventory | `services/revocart-inventory-refurb-service/**`, migrations `V2__inventory_management.sql`, service/controllers, availability/intake/approve/scrap/move code |
| Pricing/checkout | `services/revocart-pricing-checkout-service/**`, migration `V2__cart_and_checkout.sql`, `CartService`, `CartCheckoutService`, config |
| Orders | `services/revocart-order-fulfillment-service/**`, migration `V2__orders.sql`, `OrderService`, controller transitions, notification client |
| Payments | `services/revocart-payment-service/**`, migration `V2__payments.sql`, `PaymentService`, purchase/selling methods, statuses, simulated reference generation |
| Operations/acquisition | `services/revocart-operations-service/**`, migrations `V2__store_and_appointments.sql`, `V3__appointment_reschedule_history.sql`, `V4__selling_requests.sql`, `AcquisitionStatus`, `SellingRequestService`, `AppointmentService`, `StoreService`, `AcquisitionUploadService`, `NotificationInternalClient` |
| Support/notifications | `services/revocart-support-notification-service/**`, migration `V2__notifications_and_support.sql`, `NotificationService`, controllers, YAML |
| Reporting | `services/revocart-reporting-service/**`, migration `V1__baseline.sql` (baseline only), `ReportingService`, `AdminAnalyticsController`, reporting tests |
| Local infra/uploads | `docker/docker-compose.yml`, `docker/postgres/init-databases.sql`, `revocart.storage.*` and `local-upload-dir` YAML properties, `.env.example`, `README.md` |
| Historical runtime/build evidence | `docs/audit/COMPLETE_BACKEND_AUDIT.md`, `TESTING_AND_VERIFICATION.md`, `PRODUCTION_READINESS.md`, `API_INVENTORY.md`, `SECURITY_AUDIT.md`, `DATABASE_ARCHITECTURE_AUDIT.md`, `INTER_SERVICE_COMMUNICATION.md`, `KAFKA_USAGE_AUDIT.md`, `PAYMENT_GATEWAY_AUDIT.md`, `TECHNOLOGY_STACK_AUDIT.md` |
| Protected reference docs | `docs/architecture/Plan RevoCart.md`, `docs/architecture/RevoCart business workflow .pdf`, `docs/development/JWT-*.md`, `docs/development/KAFKA-*.md` |

---

## 3. Repository Baseline & Static Architecture Findings

### 3.1 Verified static baseline

| Area | Finding | Status |
|---|---|---|
| Service inventory | 2 infrastructure apps + 9 business modules in root reactor; M02 absent from source/build/gateway/Docker init; identity migration V8 consolidates `PARTNER` into `BUYER` and enforces `CHECK (code IN ('ADMIN','BUYER'))`. | `IMPLEMENTED` |
| Database isolation | Database-per-service: 9 databases; 25 Flyway migrations; 37 tables across 8 databases (identity 12, catalog 1, inventory 6, pricing 2, orders 3, payments 2, operations 8, support 3); reporting has only V1 baseline and 0 business tables; no cross-service foreign keys/entities. | `IMPLEMENTED` |
| Gateway | Spring Cloud Gateway routes to 9 services via `lb://`; JWT resource server using identity JWKS; public matchers for auth (except logout), catalog/stores/inventory availability/pricing-products/search GETs, webhooks; `/api/v1/internal/**` denied; admin `hasRole('ADMIN')`; buyer paths `hasAnyRole('ADMIN','BUYER')`; strips client-supplied `X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token` and injects JWT-derived headers (`X-Staff-Id` only if `staffId` claim exists, which identity does not issue); Redis/in-memory rate limits default 120/m, login 10/m, OTP 5/m, checkout 20/m, payments 20/m; connect/response timeouts configured at gateway. | `IMPLEMENTED` |
| Route placeholders | Gateway routes/security matchers exist for `/api/v1/search/**`, `/api/v1/pricing/products/**`, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**`, `/api/v1/repairs/**`, `/api/v1/admin/workforce/**`, `/api/v1/admin/search/**`, `/api/v1/webhooks/{payments,fulfillment,notifications}/**` with no handlers/controllers. Historical audit: returned downstream 500. | `CONFIGURED ONLY` |
| Identity auth | Registration, OTP request/verify, login, RS256 access JWT with JWKS, opaque refresh sessions (hashed, rotated, family reuse revocation), logout, profile; BCrypt hashing; admin bootstrap via `--bootstrap-admin`; customer/staff/role/permission admin APIs; outbox/DLT/replay admin APIs. | `IMPLEMENTED` |
| Identity security gaps | JWT claims: `sub`, `roles`, `permissions`, `isInternalStaff`, `tokenVersion`; no `staffId`, no Super Admin flag. Password validation length-only `8-128` (`RegisterRequest`, `CreateStaffUserRequest`, bootstrap). No MFA, no failed-login account lockout (note: `AdminLockoutGuard` prevents removal of the last active admin holding `IDENTITY_ROLE_PERM_MANAGE`, not login lockout); flat permission codes enforced only on identity admin `@PreAuthorize` endpoints; no permission groups or Redis permission caching; identity-only append-only trigger on `identity_audit_logs` (V4); access token invalidation across gateway/other services absent until 15m TTL. | `PARTIALLY IMPLEMENTED` / `PLANNED` |
| Identity Kafka | Transactional outbox + relay with retry/backoff/jitter/max attempts, failed status, admin replay audit, idempotent consumer ledger, DLT for `StaffOffboarded`. | `IMPLEMENTED` (identity only) |
| Other Kafka | Kafka dependency/config present in other services, no business producers/consumers/outbox tables. | `CONFIGURED ONLY` |
| Catalog | `catalog_products` with `product_type IN ('NEW','REFURBISHED')`, `USED` rejected; 8 seeded products; SQL/JdbcTemplate filtering/facets/sort; admin CRUD/stats; internal product/stock/stats endpoints. Elasticsearch dependency/config present but business search is PostgreSQL `LIKE`; historical catalog `/actuator/health` 503 due unused ES client/version mismatch. | `IMPLEMENTED` (core) / `CONFIGURED ONLY` (ES) |
| Inventory | Warehouses (seeded `MAIN-WH`), supplier stock receipts, individual `inventory_devices` with case-insensitive unique IMEI/serial, inspection, quality checks, refurbishment tasks, approve (`AVAILABLE`, catalog stock +1), scrap (stock -1 if available), single-device move with movement history, public availability single/batch, internal acquired-device intake idempotent by unique `selling_request_id`, stats. | `IMPLEMENTED` |
| Inventory gaps | No store-to-warehouse mapping, reservations/timeouts, low-stock thresholds/alerts, supplier master/POs/payments/reconciliation, or multi-device transfer workflow. Dual stock source conflict between catalog `stock_quantity` and inventory `AVAILABLE` devices. | `PLANNED` / `OPEN BUSINESS DECISION` |
| Pricing/checkout | `carts`, `cart_items` only; cart CRUD; preview with flat shipping fee; place order validates catalog products/stock, decrements catalog stock, creates order via internal API, clears cart with best-effort stock compensation. | `IMPLEMENTED` |
| Pricing/checkout gaps | No reservations/timeouts/idempotency keys; remote calls inside transaction; no promotions/pricing rules/coupons/tax/pickup/shipping zones/COD; no checkout enforcement of inventory device availability. | `PLANNED` / `OPEN BUSINESS DECISION` |
| Orders | `orders`, `order_items`, `order_status_history`; create `PENDING_PAYMENT`; buyer list/detail/cancel own orders (cancel in `PENDING_PAYMENT`/`CONFIRMED`, restores catalog stock); admin status transitions `PENDING_PAYMENT->CANCELLED`, `CONFIRMED->PACKED|CANCELLED`, `PACKED->SHIPPED`, `SHIPPED->DELIVERED`; internal payment-confirmed (`PENDING_PAYMENT->CONFIRMED`, idempotent if already confirmed/advanced); notification call best-effort (client catches RuntimeException and logs warning). | `IMPLEMENTED` |
| Orders gaps | Paid cancellation leaves payment `SUCCESS` with no refund/void; no courier/shipment/tracking, returns/exchange/warranty, GST invoices/credit notes, pickup/delivery modes, idempotency keys. | `PLANNED` / `OPEN BUSINESS DECISION` |
| Payments | Purchase payments methods `UPI|CARD|NETBANKING|WALLET`; generated reference `SIM-...`; status `PROCESSING->SUCCESS/FAILED`; calls order payment-confirmed; selling payments recorded by admin methods `BANK_TRANSFER|UPI|CASH|CHEQUE`, `RC-SPAY...`, `COMPLETED`/`FAILED`; buyer/admin payment visibility. | `IMPLEMENTED` (simulated/direct recording) |
| Payments gaps | Razorpay `SELECTED` but no SDK/client/webhook/credentials; no real PSP/refunds/reconciliation/COD/idempotency keys; no payout transfer execution or supplier payments; `REFUNDED` status in schema check unused. | `SELECTED` / `PLANNED` / `OPEN BUSINESS DECISION` |
| Operations/acqui | Stores (3 seeded, working days/slots/capacity), appointments home/store with history/reschedule count, buyer selling requests with future slot validation/store-or-address rules, status history/messages/audit logs, inspection start/complete, current online offer/accept/decline, collection, payment initiate/record, generic completion triggers inventory intake, stats/internal endpoints. | `IMPLEMENTED` (current baseline) |
| Acquisition conflicts | Uploads accept `IMAGE`/`DOCUMENT` + JPEG/PNG/WebP/PDF, max 10MB/file & 25MB/request, local filesystem `${REVOCART_UPLOAD_DIR:./data/uploads/acquisition}` though approved scope is product-photos-only + private S3 (MinIO properties only, no SDK); online offer workflow conflicts with face-to-face/no-online-offer; collection requires `CUSTOMER_ACCEPTED`; generic `COMPLETED` only from `PAYMENT_COMPLETED`; `VISIT_RESCHEDULED` has no incoming edge; no DB-enforced immutability of completed requests/children. | `OPEN BUSINESS DECISION` |
| Support/notifications | `notifications`, `support_tickets`, `support_ticket_messages`; buyer tickets/messages with owner isolation; admin ticket list/detail/status/messages with internal notes hidden from customers; in-app notifications list/unread-count/mark-read/read-all (buyer recipient-filtered), internal create/stats; internal support stats. | `IMPLEMENTED` |
| Support/notification gaps | Buyer notification inbox/read-unread conflicts with approved exclusion; no email/SMS provider, templates, channel/delivery status/attempt logs, retries/outbox/escalation; no support status-history table, attachments, SLA/priority/assignment; webhook placeholder only. | `OPEN BUSINESS DECISION` / `PLANNED` |
| Reporting | `ReportingService` constructs 7 `RestClient`s (identity, catalog, inventory, orders, payments, operations, support) with `X-Internal-Token`, per-section exception degradation to `available=false`; admin analytics/report endpoints require `ROLE_ADMIN`; reporting DB has no business tables. No `RestClient.Builder` bean found in reporting config; historical startup failure `UnsatisfiedDependencyException` and gateway 503. | `PARTIALLY IMPLEMENTED` (historical runtime blocker) |
| Storage/media | `revocart.storage.*` properties (endpoint/bucket/access-key/secret-key) in catalog, inventory, orders, operations, support, reporting YAML; no MinIO/S3 SDK dependency or usage in code. Only local Compose MinIO container. | `CONFIGURED ONLY` |
| Config Server | No config-server module, dependency, Compose service, or `spring.config.import`; local YAML/profiles/`.env.example` only. | `PLANNED` |
| Observability | Actuator health/info/metrics/prometheus exposure and probes in YAML; correlation ID filter/header implemented; no `micrometer-registry-prometheus` dependency found; no Prometheus/Grafana stack in Compose, dashboards, alert rules, OpenTelemetry, or JSON logging. | `IMPLEMENTED` (Actuator/correlation) / `CONFIGURED ONLY` (prometheus exposure) / `PLANNED` |
| Testing/CI | 73 test files (55 `*Test` + 18 `*IT`); root Surefire excludes `**/*IT.java`; only identity activates Failsafe with 9 IT suites; 8 non-identity `*ApplicationIT` classes exist but are not executed; no CI workflow, branch protection config remains `NOT VERIFIED`, no coverage plugin, no formatter plugin. | `PARTIALLY IMPLEMENTED` / `PLANNED` / `NOT VERIFIED` |

### 3.2 Static inventory metrics

| Metric | Verified value |
|---|---:|
| Maven modules | 11 |
| Active business modules | 9 (M01, M03-M10) + M02 retired |
| PostgreSQL databases provisioned | 9 |
| Flyway migrations | 25 |
| Tables across populated databases | 37 |
| Test Java files | 73 (55 unit/non-IT, 18 IT) |
| Identity Failsafe IT suites | 9 (historical 41 tests) |
| Non-identity `*ApplicationIT` classes not executed | 8 |
| Gateway route/security placeholder prefixes without controllers | 7 route groups (search, pricing products, admin pricing/promotions, repairs, admin workforce, admin search, webhooks) |

---

## 4. Requirement Compliance Assessment by Domain

Status describes the implemented source baseline against the expanded approved requirements; it is not fresh runtime verification.

| Domain | Status | Compliant / present baseline | Gaps or conflicting behavior |
|---|---|---|---|
| Business model & scope | `PARTIALLY IMPLEMENTED` | Single retailer, no multi-vendor; `ADMIN`/`BUYER` only, `PARTNER` removed; 9 active modules, M02 retired; `NEW`/`REFURBISHED` only; offline supplier receipt entry; buyer acquisition path exists; no supplier/partner portals. | Product-photos-only/private S3 conflict; online offer conflict; buyer notification inbox conflict; supplier master/PO/payment/reconciliation absent; completed acquisition immutability absent. |
| Architecture & platform | `PARTIALLY IMPLEMENTED` | Java 25/Spring Boot 4.1.3/Spring Cloud 2025.1.5 POM baseline; Eureka + Gateway `lb://`; DB-per-service PostgreSQL/Flyway; REST public + internal token integration; local Compose infra; Maven Wrapper. | Kafka business choreography identity-only; Config Server absent; MinIO/Elasticsearch config unused; no app Dockerfiles/production profiles/IaC/CI/backup/DR; internal auth static shared token; resilience absent. |
| Identity & access | `PARTIALLY IMPLEMENTED` | Registration/OTP/login/JWT/JWKS/refresh rotation/reuse/logout; BCrypt; role consolidation; one-time admin bootstrap; lockout guard for last admin permission manager; flat permissions in JWT and identity admin endpoints; Redis/local rate limits; identity outbox/DLT/replay. | No Super Admin flag; no permission groups/Redis permission cache; permissions enforced only identity admin; no MFA; no failed-login lockout (guard is not login lockout); password length-only 8-128; no password reset flow; no email/SMS OTP delivery; no cross-service access-token revocation; ephemeral key fallback; static secret management. |
| Catalog, CMS & merchandising | `PARTIALLY IMPLEMENTED` / `PLANNED` | Product master CRUD/admin/internal APIs, SQL search/filter/sort/facets/pagination, `NEW`/`REFURBISHED` enforcement, 8 seeds. | No dynamic attributes/values, variants, media library/multiple images, wishlist, reviews/ratings, rule-based recommendations, CMS/homepage/campaigns; ES search indexing absent; store-level availability absent. |
| Inventory, refurb & suppliers | `PARTIALLY IMPLEMENTED` | Warehouse+device master, supplier stock receipt entry, inspection/quality/refurbishment/approval gating, catalog stock +1/-1 on approve/scrap, public availability single/batch, movement history, move endpoint, idempotent acquisition intake. | No supplier master/POs/approvals/supplier payments/reconciliation; no store-warehouse mapping or store availability; no reservations/timeouts; no low-stock thresholds/alerts; no transfer workflow beyond single move; dual/unreconciled stock source. |
| Cart, checkout & promotions | `PARTIALLY IMPLEMENTED` | Buyer cart CRUD (qty 1-20 cumulative stock validation via catalog), preview with flat shipping fee, checkout place-order with catalog stock decrement + order creation + best-effort compensation. | No idempotency keys, reservations, inventory-availability enforcement; no dynamic pricing rules, coupons/discounts/cashback/promotions, tax/GST, pickup/delivery modes, shipping zones/rates/subsidies/serviceability, COD. |
| Orders, fulfillment & invoicing | `PARTIALLY IMPLEMENTED` | Order creation with snapshots/status history; owner-isolated buyer list/detail/cancel; cancel in `PENDING_PAYMENT`/`CONFIRMED` with stock restore; admin transition state machine; internal payment-confirmed idempotency; in-app notifications. | Paid cancellation leaves payment SUCCESS without refund/void; no delivery/pickup modes, courier/tracking/webhooks/labels, returns/exchange/warranty, GST invoices/e-invoicing/credit notes; no idempotency keys. |
| Payments & settlement | `PARTIALLY IMPLEMENTED` / `SELECTED` Razorpay | Purchase payment lifecycle simulated (methods UPI/CARD/NETBANKING/WALLET, `SIM-...`), order confirmation integration; selling payment recording (BANK_TRANSFER/UPI/CASH/CHEQUE, `RC-SPAY...`); buyer/admin views. | Razorpay selected, not integrated; no webhooks/signature verification; no refunds/voids/credit notes; no reconciliation/settlement reports; no COD; no payout execution/KYC/tax; no supplier payments; no idempotency keys. |
| Operations (stores & appointments) | `PARTIALLY IMPLEMENTED` | Stores master/slots (3 seeds), home/store appointments, history/reschedule, public slots, admin schedule/reschedule/status, internal APIs; selling-request status sync/notifications. | No capacity locking/concurrency control; `VISIT_RESCHEDULED` unreachable; no repairs/workforce implementation (gateway placeholders only); serviceability rules open; no store-warehouse availability link. |
| Used-mobile acquisition | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` | Submission validation, `RC-SELL...` references, appointments, mandatory inspection sequence and `INSPECTION_FAILED` terminal, collection/payment recording, completion → idempotent inventory intake with rollback on failure, status/messages/audit tables, stats/internal APIs. | Upload accepts DOCUMENT/PDF + local FS (conflict); online offer/accept/decline exists (conflict); collection gated by online acceptance; no DB-enforced immutable completed records; synchronous remote intake inside transaction without outbox/compensation; histories not DB-immutable; notification client failure swallowed. |
| Support & notifications | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` | Buyer tickets/messages owner-isolated; admin ticket status/messages/internal notes; in-app notifications internal create + buyer list/read/unread; internal stats. | Buyer inbox/read-unread conflicts with approved exclusion; no email/SMS delivery, templates, channel/delivery logs, retries/DLT/escalation; no support attachments, SLA/priority/assignment, status history; webhook placeholder only. |
| Reporting & analytics | `PARTIALLY IMPLEMENTED` (historical startup blocker) | Read-only aggregation over 7 internal stats endpoints, per-section degradation, admin analytics/report controllers, 0 business tables. | Historical startup failure due missing `RestClient.Builder` bean (service unreachable, gateway 503); no trends/date ranges/saved reports/read models, exports, GST/finance/reconciliation/payout reports, report access audit/fine-grained permissions; live aggregation only; no client resilience. |
| Security, data protection & audit | `PARTIALLY IMPLEMENTED` | Gateway JWT/authz rules/header stripping/re-injection; internal route denial at gateway; owner isolation across commerce/acquisition/payments/support/notifications; internal token checks; identity audit append-only trigger; rate limiting; last-admin guard; upload size/MIME allowlist/path guard/owner checks. | Shared static internal token; no cross-service revocation; no DB immutability beyond identity audit; no unified audit/PII encryption/masking/retention/erasure/export; MIME-only upload validation/no AV/encryption/signed URLs; no real payment security/PCI scope; CORS localhost/XFF trust/public Swagger/local HTTP; secrets in env/local defaults/ephemeral key fallback. |
| API contracts & integration | `PARTIALLY IMPLEMENTED` | REST/OpenAPI/Springdoc; gateway APIs; `/internal/v1/**` token-protected endpoints; global exception handlers; correlation IDs. | Inconsistent success/error envelopes; historical 500 error defects (malformed page, missing productIds, identity internal invalid token, routed unimplemented paths); no general idempotency; no internal client timeouts/retries/circuit breakers; remote calls inside transactions; webhook handlers absent; Kafka events beyond identity absent. |
| Observability | `PARTIALLY IMPLEMENTED` / `PLANNED` | Actuator health/info/metrics/prometheus exposure; probes; correlation ID propagation/response header. | No Prometheus registry dependency; no Prometheus/Grafana stack/dashboards/alerts; no OpenTelemetry tracing; human-readable logs only; historical catalog health 503; historical reporting 503. |
| Testing, CI & quality | `PARTIALLY IMPLEMENTED` / `PLANNED` / `NOT VERIFIED` | JUnit 5/Spring Boot Test/Testcontainers deps; 73 test files; identity 9 Failsafe IT suites; historical `clean verify` 200 tests passed (historical only). | Non-identity coverage shallow (foundation/security/status); 8 `*ApplicationIT` excluded from Surefire not executed; no real-startup/context/cross-service/contract/negative-defect tests; no JaCoCo; no GitHub Actions CI; branch protection not verifiable/`NOT VERIFIED`; no Google Java Format/Spotless. |

---

## 5. Implementation Conflicts / Gaps Requiring Business Decisions

All conflicts below are **`OPEN BUSINESS DECISION`** and remain unresolved in source/behavior. They are mapped to D/OD identifiers maintained in `docs/architecture/01-architecture-overview-and-service-reconciliation.md` and `docs/traceability/REQUIREMENTS_TRACEABILITY.md`.

| Decision ID | Conflict / gap | Current implementation evidence | Approved requirement | Status |
|---|---|---|---|---|
| OD-01 (D-02) | Online offer/counter-offer workflow vs face-to-face pricing | Admin `POST /api/v1/admin/selling-requests/{id}/offer`; buyer `offer/accept` and `offer/decline`; states `OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED`; offer columns `offer_amount`, `offer_notes`, `offer_made_at/by`, `offer_version`, customer decision fields; collection requires `CUSTOMER_ACCEPTED`. | Face-to-face pricing with no online offer/counter-offer/accept-decline; in-person payment recording. | `OPEN BUSINESS DECISION` |
| OD-02 (D-01) | Acquisition upload scope/storage | Accepts `attachment_type IN ('IMAGE','DOCUMENT')` and MIME `image/jpeg`, `image/png`, `image/webp`, `application/pdf`; stores on local filesystem `${REVOCART_UPLOAD_DIR:./data/uploads/acquisition}`; MinIO properties only, no SDK. | Product photos only; no supporting documents/invoices/identity documents as buyer uploads; private S3-compatible storage. | `OPEN BUSINESS DECISION` |
| OD-03 (D-03) | Buyer notification inbox exclusion and delivery scope | Notifications table has `is_read`, `read_at`; buyer endpoints list/unread-count/mark read/read-all. No email/SMS/templates/delivery logs/retries/escalation; callers swallow notification failures. | No buyer notification inbox/read-unread; email/SMS/templates/logs/retries/escalation required for notifications. | `OPEN BUSINESS DECISION` |
| OD-04 | Super Admin privilege | JWT has `roles`, flat `permissions`, `is_internal_staff`, `tokenVersion`; no Super Admin flag/claim. | Super Admin as an `ADMIN` privilege flag (not separate role). | `OPEN BUSINESS DECISION` |
| OD-05 | Permission groups, Redis caching, enforcement, revocation, legacy seeds | Flat permission codes applied only on identity admin endpoints; no groups/cache; legacy retired-module seeds remain; gateway/services validate JWT signature only; access tokens valid until TTL after logout. | Permission groups + Redis caching; granular cross-service admin authorization; consistent token revocation. | `OPEN BUSINESS DECISION` |
| OD-06 | MFA/password/lockout | No MFA/TOTP/recovery; password length-only 8-128; `AdminLockoutGuard` is last-admin permission-manager protection, not failed-login lockout; login rate limit is request throttling; no reset flow. | MFA, password complexity/breach/history, failed-login account lockout/unlock. | `OPEN BUSINESS DECISION` |
| OD-07 (D-07) | Razorpay/refunds/reconciliation/COD/payouts | Purchase references generated `SIM-...`; selling payments recorded directly; `REFUNDED` status unused; paid cancellation leaves payment SUCCESS; no PSP webhook signature/idempotency/refund/COD/reconciliation/payout provider; Razorpay selected only. | Razorpay gateway integration, refunds/voids, paid-cancel consistency, COD, payout execution, reconciliation. | `OPEN BUSINESS DECISION` |
| OD-08 | Authoritative stock source & inventory model | Catalog `stock_quantity` adjusted by inventory approve/scrap and checkout/cancel; inventory availability counts `AVAILABLE` devices; stores (M08) unlinked to warehouses (M04); no reservations/timeouts; transfer limited to single device move; no low-stock alerts. | Store availability mapping, reservations/timeouts, low-stock alerts, transfer workflow, single authoritative stock source/reconciliation. | `OPEN BUSINESS DECISION` |
| OD-09 | Offline supplier data depth | Only `supplier_name` + optional invoice reference on `supplier_stock_receipts` and direct device intake; no supplier master/POs/approvals/supplier payments/reconciliation. | Offline external supplier purchasing support (no supplier login/portal). | `OPEN BUSINESS DECISION` |
| OD-10 | Fulfillment, shipping, returns, GST | Only flat configurable shipping fee, single shipping address, statuses up to `DELIVERED`; webhook placeholder no handler; no tax/invoice/return tables. | Delivery/pickup, shipping zones/rates/subsidies/serviceability, courier integration, returns/warranty, GST invoices/credit notes. | `OPEN BUSINESS DECISION` |
| OD-11 | CMS/media/catalog enrichment | Catalog has `specs TEXT`, single `image_url`, no variants/attributes/media/wishlist/reviews/recommendations/CMS. | Dynamic attributes/variants, media library/CMS, wishlist, reviews, rule-based recommendations (no ML, Admin UI excluded). | `OPEN BUSINESS DECISION` |
| OD-12 (D-04, D-05, D-08) | Kafka/Config Server/ES/S3/reporting/internal auth | Kafka identity-only; Config Server absent; Elasticsearch config unused and historical health 503; MinIO config unused; reporting startup fails historically due missing `RestClient.Builder`; internal auth static shared `X-Internal-Token`. | REST+Kafka event architecture; Config Server; reporting aggregation; MinIO/S3; secure service-to-service auth. | `OPEN BUSINESS DECISION` |
| OD-13 | API consistency, idempotency, immutability, audit/PII, observability, testing/CI/deployment | Historical 500-only error defects; no general idempotency store; remote calls in transactions/no resilience; only identity audit DB-immutable; no unified audit/PII controls/retention; no Prometheus registry/Grafana/OTel/JSON logs; no CI/JaCoCo/format/Failsafe rollout; no Dockerfiles/prod profiles/IaC/backup/DR. | Idempotency, uniform error contract, immutable completed acquisition records, unified audit, observability stack, CI/branch protection/Google Java Format, containerized deployable operations. | `OPEN BUSINESS DECISION` |

---

## 6. Security/Data/Integration/Operational Assessment

### 6.1 Security assessment

- **Implemented controls:** JWT validation at gateway and services; gateway strips spoofable identity/internal headers and injects JWT-derived headers; `/api/v1/internal/**` denied at gateway; admin/buyer route groups; downstream `@PreAuthorize` role checks and owner isolation filters across orders, payments, selling requests/attachments, selling payments, notifications, support tickets; BCrypt password hashing; RS256 JWKS; refresh token hashing/rotation/reuse family revocation; login/OTP rate limits in identity and gateway (Redis with local fallback); internal token constant-time validation on internal controllers (shared header); identity audit append-only trigger; last-admin permission-manager guard; upload size/MIME allowlist/random file names/path normalization/owner-access checks.
- **Security gaps/risks:** shared static default internal token; direct service ports expose internal endpoints if network reachable; logout/suspension token revocation only enforced by identity (gateway/others accept access JWT until 15m expiry); no MFA, failed-login lockout, password complexity/breach/history, password reset; permissions enforced only in identity admin endpoints; no permission groups/Redis cache; no Super Admin flag; ephemeral RSA key generated when PEM env absent with no production fail-fast; uploads validate MIME header only (no magic-byte/AV/encryption/signed URLs); payments simulated; no real PSP signature verification; CORS localhost wildcard with credentials; rate-limit key prefers untrusted `X-Forwarded-For`; public Swagger/actuator; local HTTP; no production secrets manager/Config Server; no unified audit or PII encryption/retention/erasure/export. Historical defects: identity internal stats bad token returned 500; cross-service error inconsistencies.
- **Classification:** security baseline is `PARTIALLY IMPLEMENTED`; production security controls are `PLANNED`/`OPEN BUSINESS DECISION`; fresh verification `NOT VERIFIED`.

### 6.2 Data assessment

- **Ownership/isolation:** each service owns its schema via Flyway; no shared DB/entities/cross-service FKs; cross-service references are logical IDs verified through internal APIs; reporting owns no business tables.
- **Schema baseline:** 25 migrations/37 tables; identity 12, catalog 1, inventory 6, pricing 2 (`carts`, `cart_items` only), orders 3, payments 2, operations 8, support 3, reporting V1 baseline only. Acquisition state history/messages/audit tables exist; inventory movement history exists; order/appointment history exist. No support status-history table.
- **Immutability/retention:** only `identity_audit_logs` has DB append-only trigger (UPDATE/DELETE rejected). Other history/audit/movement/outbox replay audit tables are append-by-convention only. Completed acquisition records are not DB-immutable. PII (email, phone, address, IMEI/serial, ticket/notification content) stored as plain columns; no field encryption/masking/retention/erasure/export/redaction controls found.
- **Consistency:** checkout local DB transaction calls catalog/orders synchronously and compensates stock best-effort; payments insert locally then call orders confirmation and mark FAILED on failure; acquisition completion calls inventory intake synchronously inside transaction with rollback and idempotent inventory intake; notifications are best-effort/swallowed. No outbox/compensation outside identity; no idempotency keys.
- **Conflict:** catalog `stock_quantity` vs inventory `AVAILABLE` devices is dual/unreconciled (OD-08); acquisition completed immutability absent (OD-13); local filesystem uploads vs private S3/photo-only requirement (OD-02).

### 6.3 Integration assessment

- **Implemented synchronous internal REST:** pricing→catalog (product/stock), pricing→orders (create), orders→notifications, payments→orders (lookup/payment-confirmed), payments→catalog (stock adjust), operations→inventory (acquired-device intake), operations→payments (record selling payment/list), operations→notifications, inventory→catalog (validate/adjust stock), reporting→7 services stats. All use `X-Internal-Token`; clients use `RestClient` without configured timeouts/retries/circuit breakers; several calls inside transactions.
- **Implemented async:** identity outbox/relay/consumer/DLT/replay (`StaffOffboarded` consumer); protected Kafka reliability docs unchanged. Other 8 services Kafka starter/config only (`CONFIGURED ONLY`).
- **External boundaries:** Razorpay `SELECTED`/integration `PLANNED`; selling payout provider `PLANNED`; email/SMS `PLANNED`; private S3/MinIO `CONFIGURED ONLY` properties + local FS actual; courier/shipping `PLANNED`; Elasticsearch `CONFIGURED ONLY` unused; Config Server `PLANNED`; GST/invoice providers `PLANNED`; webhooks placeholders `CONFIGURED ONLY`.
- **Historical defects:** reporting gateway 503/startup bean failure; catalog health 503 ES mismatch; routed unimplemented paths 500; fake webhook paths 500; error-code inconsistencies.

### 6.4 Operational assessment

- **Ready/local baseline:** Compose provides 5 infra containers; Maven Wrapper; local profiles; Actuator endpoints; README startup steps; identity-only Failsafe ITs.
- **Not production ready:** reporting historical startup blocker; catalog historical health DOWN; no app Dockerfiles/container images; no prod/staging profiles, IaC, deployment manifests, backups/DR; no CI/CD/GitHub Actions; no branch protection config; no Prometheus registry/scrape/Grafana/alerting; no OpenTelemetry/JSON logging; no Config Server/secrets manager; no internal client resilience; no health/status dependency handling beyond actuator; local filesystem uploads; MinIO/ES unused; no test coverage tooling/format enforcement.
- **Execution status:** `NOT VERIFIED`; historical prior-audit runtime smoke recorded 10/11 apps started (reporting failed) and green historical build/200 tests. Those results are not re-validated here.

---

## 7. Testing/Execution Evidence Status

### 7.1 Phase A/B execution statement

- **No tests, Maven builds, Testcontainers, API tests, or microservices were executed during Phase A or Phase B.**
- **Fresh execution status:** **`NOT VERIFIED`**.
- No build artifacts were generated; no databases were created/dropped; no containers were started/stopped; no Git commits/pushes were made by either phase.
- Historical prior-audit evidence (below) is retained as **historical only** and not represented as fresh verification.

### 7.2 Historical prior-audit evidence (not re-run)

| Evidence | Historical result | Label |
|---|---|---|
| Full Maven `clean verify` (prior audit) | `BUILD SUCCESS`, 200 tests, 0 failures/errors/skipped across 11 modules: Eureka 1, Gateway 16, Identity 137 (96 unit + 41 Testcontainers IT), Catalog 3, Inventory 11, Pricing 3, Orders 3, Payments 3, Operations 12, Support 3, Reporting 8 | Historical only; fresh `NOT VERIFIED` |
| Runtime smoke (prior audit) | 10/11 apps started/registered; reporting failed startup (`RestClient.Builder` bean missing); gateway reporting endpoints 503; catalog actuator health 503 (ES client mismatch); purchase payments `SIM-...`; paid cancellation leaves payment SUCCESS; API error-contract 500 defects; identity internal invalid token 500 | Historical only; fresh `NOT VERIFIED` |
| Failsafe IT execution (prior audit) | Only identity runs 9 IT suites (41 tests); 8 non-identity `*ApplicationIT` classes not executed by `clean verify` | Historical only; structural POM/test evidence re-verified statically |
| Testing tooling (static) | JUnit 5/Spring Boot Test/Testcontainers deps; no JaCoCo; no Google Java Format/Spotless; no `.github`/CI; branch protection not present in repo/`NOT VERIFIED` | `PARTIALLY IMPLEMENTED` / `PLANNED` / `NOT VERIFIED` |

### 7.3 Static test-asset inventory (re-verified in Phase A/B)

- 73 test Java files total: 55 `*Test.java` + 18 `*IT.java`; identity has 9 Failsafe IT suites (including bounded-context integration tests such as `AdminLockoutIT`, outbox claiming/replay, consumer/offline reliability, auth flow, rate limiting, Flyway upgrade); other services mostly foundation/API-security/status tests; reporting 8 tests use mocks/narrow setup and historically did not catch real startup failure.
- Root POM Surefire includes `**/*Test.java`, `**/*Tests.java` and excludes `**/*IT.java`; Failsafe configured in plugin management (`**/*IT.java`) but only identity POM activates it with executions.
- 8 non-identity `*ApplicationIT.java` classes exist but are not executed by default build.

---

## 8. Traceability & Documentation Impact

### 8.1 Traceability taxonomy established

Requirement ID domains for the centralized matrix (`docs/traceability/REQUIREMENTS_TRACEABILITY.md`):

| Domain | IDs | Coverage focus |
|---|---|---|
| Business model & scope | BM-01..BM-07 | Single retailer, roles, module baseline, NEW/REFURBISHED, offline supplier, acquisition scope, exclusions |
| Architecture & platform | ARCH-01..ARCH-16 | Stack, Eureka/Gateway, DB per service, REST/Kafka, outbox reliability, Redis rate limit, Config Server, Compose, deployment/prod ops, ES, MinIO/S3, OpenAPI, gateway placeholders, reporting, operability |
| Identity & access | IDN-01..IDN-18 | Registration/OTP/login/JWT/refresh, BCrypt, roles, bootstrap/safety, permissions/groups/Super Admin/MFA/lockout/policy/reset/delivery, admin APIs, revocation, rate limits, key management |
| Catalog, CMS & merchandising | CAT-01..CAT-11 | Product master, search, admin/internal APIs, dynamic attributes/variants/media/wishlist/reviews/recommendations/CMS/store availability |
| Inventory, refurb & suppliers | INV-01..INV-17 | Warehouses, devices, supplier intake/offline, inspection/quality/refurb approval, stock adjust, availability, idempotent intake, movement, supplier master/PO/payment/reconciliation, store mapping, reservations, low-stock, transfers, authoritative stock |
| Cart, checkout & pricing/promotions | CHK-01..CHK-11 | Cart, preview, place order, idempotency, pricing rules, coupons/promotions, tax/GST, delivery/pickup, shipping zones/rates/subsidies/serviceability, COD, inventory enforcement |
| Orders, fulfillment, shipping, returns & invoicing | ORD-01..ORD-10 | Creation/snapshots/history, buyer cancel/ownership, admin transitions, payment-confirmed idempotency, paid cancellation/refunds, delivery/pickup, courier/tracking/webhooks/labels, returns/exchange/warranty, GST invoices/credit notes, lifecycle notifications |
| Payments & settlement | PAY-01..PAY-11 | Purchase simulation, selling payment recording, Razorpay selected/integration, real PSP/webhooks/signatures/idempotency, refunds/voids, reconciliation/settlement, COD, payout execution, supplier payments, payment idempotency, visibility/ownership |
| Operations (stores & appointments) | OPS-01..OPS-04 | Store master/slots/seeds, appointments home/store/history/reschedule, repairs/workforce placeholders, status sync/notifications |
| Used-mobile acquisition | ACQ-01..ACQ-15 | Submission details/slots/appointment, product-photos-only uploads, private S3, protected access, appointments, mandatory inspection, no online offer/face-to-face pricing, in-person payment recording, collection/completion, inventory intake, completed immutability, state machine/history/messages/audit, customer notifications, no inbox, stats/internal APIs |
| Support & notifications | SUP-01..SUP-04, NOT-01..NOT-07 | Tickets/messages/status/ownership, attachments, SLA/priority/assignment, status history, in-app notifications, no buyer inbox exclusion, email/SMS, templates/preferences, delivery logs, retries/DLT/escalation, webhook placeholder |
| Reporting & analytics | RPT-01..RPT-08 | Read-only aggregation/degradation, admin overview/sections, historical trends/filters/read models, scheduled exports, GST/finance/reconciliation/supplier reporting, access audit/fine-grained permissions, notification metrics, service health/availability |
| Security, data protection & audit | SEC-01..SEC-12 | Gateway/service authz, ownership, service-to-service auth, unified/tamper-evident audit/immutable histories, completed acquisition immutability, upload security, PII protection, secrets/JWT lifecycle, payment security/PCI, edge/network hardening, rate limiting, admin safety |
| API contracts, integration & resilience | API-01..API-10 | REST/OpenAPI, uniform error contract, idempotency keys, internal APIs, resilience, cross-service consistency/compensation, external webhooks, Kafka choreography, distributed event reliability, reporting fault tolerance |
| Observability | OBS-01..OBS-06 | Actuator/probes, Prometheus registry/scrape, Prometheus/Grafana stack, OpenTelemetry, JSON logs, correlation IDs |
| Testing, CI & quality | TST-01..TST-09 | JUnit/Mockito/Boot Test/Testcontainers, Failsafe rollout, business-flow coverage, startup/health verification, coverage measurement, GitHub Actions CI, branch protection, Google Java Format, negative/contract/security tests |

### 8.2 Documentation defects identified for correction

- Prior module/architecture docs described `checkout_sessions`/snapshot tables in M05 although the actual schema has only `carts`/`cart_items` — corrected.
- Prior docs implied support ticket status history exists although no such table exists — corrected.
- Broad "complete backend baseline"/completed-feature claims needed `PARTIALLY IMPLEMENTED`/`PLANNED`/`CONFIGURED ONLY`/`SELECTED`/`NOT VERIFIED` labeling against expanded scope — corrected.
- Acquisition uploads need **product photos only** scope; supporting documents/invoices/identity documents must not be documented as required buyer uploads — corrected, with current DOCUMENT/PDF behavior recorded as conflict.
- MinIO/storage configuration wording must list exactly the services whose YAML declares `revocart.storage.*` (catalog, inventory, orders, operations, support, reporting) without claiming SDK usage — corrected.
- Admin lockout guard needed clarification as last-admin permission-manager protection rather than failed-login lockout — corrected.
- Notification client failure handling clarified as caught/logged/swallowed (best-effort), not propagating — corrected.
- Mermaid diagrams for architecture, communication, auth flow, acquisition/inventory/order/payment lifecycles, ERDs, critical sequences, and data flow were missing for the expanded scope — added/updated.
- Protected documents required exact preservation — verified by hash baseline; unchanged.

### 8.3 Documentation impacted

- Updated: `README.md`; `docs/architecture/01-architecture-overview-and-service-reconciliation.md`; `02-api-security-and-integration-standards.md`; `03-data-events-and-distributed-workflows.md`; `04-developer-guide-testing-and-operations.md`; module docs `module-01-identity-and-access.md` and `module-03-product-catalog-and-search.md` through `module-10-reporting-and-analytics.md`. `docs/modules/module-02-partner-and-procurement.md` was already deleted in the pre-existing working tree with the retired M02 service and was not touched by Phase B.
- Created: `docs/architecture/05-service-erds.md`, `06-critical-workflow-sequence-diagrams.md`, `07-data-flow-and-external-integrations.md`, `docs/traceability/REQUIREMENTS_TRACEABILITY.md`, and this archive `docs/audit/EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md`.
- No duplicate parallel docs created; existing structure/naming preserved; protected docs unchanged.

---

## 9. Approved Phase B Documentation Plan

Approved after Phase A description and executed as documentation-only edits:

1. **Governance/overview:** Update `README.md` with expanded-scope status, historical-vs-fresh execution statement, product-photos-only acquisition scope, conflicts/open decisions, and doc index; update architecture `01` with expanded model, platform status, D-01..D-08 deviations, OD-01..OD-13 decisions, Mermaid architecture/communication diagrams, and links.
2. **Architecture standards:** Rewrite/update `02` (API/error conventions, auth flow, expanded identity/security comparison, role matrix, permissions, gateway rules, internal API/token contract, uploads conflict, deviations); `03` (data ownership, 25 migrations/37 tables, corrected M05/M09 schema, state machines, internal integration table/failure behavior, DB/messaging diagram, transaction consistency, Kafka/outbox identity-only status); `04` (repo layout, conventions, Java/tooling gaps, env vars, build/test strategy, historical 200-test table vs `NOT VERIFIED`, local infra/startup, health/observability gaps, troubleshooting, operations decisions).
3. **New architecture views:** `05` exact Mermaid ERDs per database (all 37 tables) + logical references/migrations; `06` critical sequence diagrams labeled implemented vs planned/open decisions; `07` data-flow diagram, ownership/PII map, internal/external data movement and integration boundary table.
4. **Module docs:** Update all 9 active module docs with status labels, owned tables/APIs/security, expanded-scope gaps and `OPEN BUSINESS DECISION` items, product-photos-only scope, corrected schema claims, and cross-links.
5. **Traceability:** Create `docs/traceability/REQUIREMENTS_TRACEABILITY.md` with all requirement IDs/domains, statuses/evidence, D/OD cross-reference, coverage/constraint verification, evidence index, `NOT VERIFIED` execution statement.
6. **Audit archive:** Create this Phase A archive in 10-section format recording scope, method, baseline findings, domain compliance, conflicts, security/data/integration/operations assessment, testing status, traceability/documentation impact, Phase B plan, and conclusion.
7. **Validation:** Verify protected doc hashes unchanged; verify git status differs from pre-Phase-B baseline only in intended documentation files (no source/config/build/test changes); ensure no execution occurred; deliver final summary listing all created/modified docs, key changes, unresolved decisions, and no-source/infrastructure-change confirmation.

**Constraints retained throughout Phase B:** no Java/DTO/entity/schema/migration/config/dependency/Docker/CI/port/Git changes; no commits/pushes; no tests/builds/Testcontainers/API tests/services; pre-existing uncommitted working-tree changes untouched; protected docs exact; all fresh execution statuses `NOT VERIFIED`.

---

## 10. Phase A Conclusion / Exit Status

- **Phase A outcome:** Completed static, read-only expanded-requirements audit against verified repository evidence. The repository is a substantial 9-business-module + 2-infrastructure backend source baseline (single retailer, `ADMIN`/`BUYER`, M02 retired, PostgreSQL database-per-service, REST + identity-only Kafka outbox/DLT), **not complete** against the expanded approved scope and **not production-ready**.
- **Key baseline blockers/conflicts:** reporting startup defect (`RestClient.Builder` missing, historical); catalog health DOWN due unused Elasticsearch config (historical); simulated purchase payments/direct payout recording vs Razorpay/refunds/COD; acquisition uploads/online-offer/buyer-notification-inbox conflicts with approved scope; dual stock sources; static internal auth; missing expanded catalog/CMS/promotions/fulfillment/returns/GST/supplier/observability/testing/CI capabilities; listed `OPEN BUSINESS DECISION` items OD-01..OD-13.
- **Execution status:** **`NOT VERIFIED`** — no builds/tests/runtime performed in Phase A or Phase B; all prior audit build/runtime results remain historical only.
- **Protected documents:** preserved unchanged (hash-verified at final validation).
- **Source/infrastructure/Git state:** no Java, DTO, entity, schema, migration, configuration, dependency, Docker, CI/CD, port, or Git changes by Phase A or Phase B; pre-existing uncommitted working-tree changes untouched; no commits/pushes.
- **Exit status:** **Phase A approved; Phase B documentation-only update authorized and executed** per Section 9. Unresolved conflicts remain documented as `OPEN BUSINESS DECISION` for future business/technical decision and separately approved implementation phases.
