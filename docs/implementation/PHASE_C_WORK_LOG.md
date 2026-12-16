# Phase C Work Log

**Started:** 2026-12-16
**Branch/state:** `main`, uncommitted working tree; no commits or pushes.
**Execution status:** **`NOT VERIFIED`** — no Maven build, automated test, Testcontainers run, API test, or service startup has been executed in Phase C.

This log records Phase C files and remaining work. Requirement status labels and the dependency-ordered backlog are maintained in `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md`.

---

## 1. Change Set — 2026-12-16

### 1.1 Source changes

| File | Change | WP | Status |
|---|---|---|---|
| `services/revocart-reporting-service/src/main/java/com/revocart/reporting/config/RestClientConfig.java` | New configuration class exposing `RestClient.Builder` via `RestClient.builder()`; supplies the dependency required by `ReportingService` without adding timeouts/retries or changing aggregation behavior. Static inspection of Spring Boot 4.1.3 `RestClientAutoConfiguration` confirms its builder bean is `@ConditionalOnMissingBean`, so no duplicate bean is expected. | C0-01 / C9-01 | `IMPLEMENTED` (source) / `NOT VERIFIED` (runtime) |
| `services/revocart-catalog-search-service/src/main/resources/db/migration/V3__remove_catalog_stock_authority.sql` | Drops `catalog_products.stock_quantity`; catalog stock authority removed. | C2-06 / C3-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` (migration) |
| `services/revocart-catalog-search-service/.../service/CatalogService.java`, `controller/InternalCatalogController.java` | Stock field/update paths and stock-adjustment endpoint removed; product master APIs retained. | C2-06 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/src/main/resources/db/migration/V3__inventory_authority_and_reservations.sql` | 6 new tables (`inventory_product_configs`, `inventory_stock_items`, `inventory_stock_movements`, `inventory_stock_transfers`, `inventory_reservations`, `inventory_reservation_items`), location type/store mapping, device `RESERVED`/`SOLD` columns/statuses, 8 quantity seed items and `OPENING_BALANCE` movements. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` (migration) |
| `services/revocart-inventory-refurb-service/.../service/InventoryStockService.java` | Authoritative availability (serialized + quantity), row-locked reservations/commit/release/expiry, quantity receipts/adjustments/transfers, thresholds/low-stock, movement audit, product configs. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/.../service/InventoryService.java` | Catalog stock sync removed; store mapping/warehouse fields; device guards for `RESERVED`/`SOLD`; quantity/low-stock stats. | C3-02/C3-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/.../controller/InternalInventoryController.java`, `AdminInventoryController.java`, `InventoryAvailabilityController.java` | Availability/reservation/internal stock endpoints; admin receipts/adjustments/transfers/thresholds/config/store mapping; public availability switched to combined stock service. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/.../config/ReservationExpiryJob.java`, `InventoryRefurbServiceApplication.java`, `application.yml` | Scheduled expiry release; `@EnableScheduling`; configurable TTL/scan interval (default `PT15M`/`60000`). | C3-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-pricing-checkout-service/.../client/InventoryInternalClient.java`, `service/CartCheckoutService.java`, `client/CatalogInternalClient.java`, `application.yml` | M04 availability and reservation integration; `CHK-...` reference passed to orders; release on order-create failure; catalog stock adjustment removed; inventory URL/token config. | C4-07 / C4-09 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-order-fulfillment-service/src/main/resources/db/migration/V3__order_inventory_reservations.sql` | Adds `orders.reservation_reference` with a partial unique index. | C5-07 | `IMPLEMENTED` (source) / `NOT VERIFIED` (migration) |
| `services/revocart-order-fulfillment-service/.../client/InventoryInternalClient.java`, `service/OrderService.java`, `application.yml`, deleted `client/CatalogInternalClient.java` | Reservation reference persisted; commit on payment confirmation; release on buyer/admin cancellation; catalog stock restore removed; inventory URL/token config. | C5-07 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/src/test/java/.../InventoryApiSecurityTest.java` | `InventoryStockService` mock and new availability response shape. | C3-02 | `IMPLEMENTED` (source) / `NOT VERIFIED` (test not run) |

### 1.2 Documentation changes

| File | Change |
|---|---|
| `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md` | New Phase C dependency-aware backlog: work packages C0–C10, dependency order, affected services, OD mapping, unblocked queue, first task, coverage index, work log. |
| `docs/implementation/PHASE_C_WORK_LOG.md` | New running work log (this file). |
| `docs/modules/module-10-reporting-and-analytics.md` | Reporting status updated: source-level `RestClient.Builder` wiring repaired; runtime remains `NOT VERIFIED`; OD-12/OD-13 architecture/resilience still open. |
| `docs/traceability/REQUIREMENTS_TRACEABILITY.md` | ARCH-15, RPT-01, RPT-08, D-04 and reporting domain overview updated to record the source fix without claiming runtime verification. |
| `docs/architecture/01-architecture-overview-and-service-reconciliation.md` | D-04 row updated. |
| `docs/architecture/03-data-events-and-distributed-workflows.md` | Reporting integration/failure notes updated. |
| `docs/architecture/04-developer-guide-testing-and-operations.md` | Startup/troubleshooting/OD references updated. |
| `docs/architecture/05-service-erds.md` | Reporting/no-ERD note and cross-service reference status updated. |
| `docs/architecture/06-critical-workflow-sequence-diagrams.md` | Reporting sequence note updated. |
| `docs/architecture/07-data-flow-and-external-integrations.md` | Reporting data-flow note and OD-12 wording updated. |
| `README.md` | Audit note and documentation index updated. |
| `docs/implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md` | New detailed OD-08/M04 plan: schema, APIs, reservation lifecycle, movement audit, store mapping, low-stock behavior, pending settings, verification plan. |
| `docs/architecture/01-architecture-overview-and-service-reconciliation.md` | OD-08 direction/status, §7.1 approved direction and pending details, status table row. |
| `docs/architecture/03-data-events-and-distributed-workflows.md` | Checkout/stock/reservation consistency notes and OD-08 row updated. |
| `docs/architecture/05-service-erds.md` | Migration/table inventory, catalog stock removal, M04 V3 ERD/tables, reservations, orders reservation reference, cross-service notes. |
| `docs/modules/module-03-product-catalog-and-search.md` | Catalog stock authority removed; availability via M04. |
| `docs/modules/module-04-inventory-and-refurbishment-quality.md` | Rewritten for authoritative stock, both models, reservations, transfers, store mapping, low-stock. |
| `docs/modules/module-05-pricing-promotions-and-checkout.md` | Checkout reservation flow and no catalog decrement. |
| `docs/modules/module-06-order-management-and-fulfillment.md` | Reservation reference, commit on payment, release on cancel. |
| `docs/modules/module-08-repair-store-and-workforce.md` | OD-08 note: M04 location mapping; booking/serviceability still open. |
| `docs/traceability/REQUIREMENTS_TRACEABILITY.md` | CAT-11, INV-01/02/06/07/13..17, CHK-01/03/11, ORD-02..04, OPS-01/02, API-06 and OD-08 updated. |
| `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md` | C2-06, C3-02..C3-05, C4-07, C4-09, C5-07, C7-04, OD mapping/dependency notes and work log updated. |

### 1.4 OD-08 completion and CAT-07 wishlist (2026-12-16 continuation)

| File | Change | WP | Status |
|---|---|---|---|
| `services/revocart-inventory-refurb-service/.../service/InventoryStockService.java` | Expiry release re-checks the locked reservation status; expiry no longer reverses a reservation committed concurrently. | C3-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/.../service/InventoryService.java` | `STORE` inventory locations can be created without a store mapping; store-mapping call accepts null `storeId` to clear a mapping. | C3-02 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-catalog-search-service/.../db/migration/V4__wishlist.sql` | New `wishlist_items` table (user + product unique, FK to catalog product, indexes). | C2-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-catalog-search-service/.../service/WishlistService.java`, `controller/WishlistController.java` | Buyer wishlist list/add/remove, active-product validation, idempotent add/remove, ownership from JWT subject. | C2-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `infrastructure/revocart-gateway/src/main/resources/application.yml`, `.../security/GatewaySecurityConfig.java` | `/api/v1/wishlist/**` route to catalog service and authenticated BUYER/ADMIN path matcher. | C2-03 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `docs/modules/module-03-product-catalog-and-search.md`, `module-04-inventory-and-refurbishment-quality.md`, `M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md`, architecture `01`/`03`/`05`/`07`, traceability, backlog | Documentation updated for OD-08 fixes and CAT-07 wishlist; counts now 29 migrations / 44 tables. | C2-03 / C3-02 / C3-03 | Documentation only; `NOT VERIFIED` |

### 1.5 Layered M04 inventory implementation (2026-12-16 continuation)

| File area | Change | WP | Status |
|---|---|---|---|
| `services/revocart-inventory-refurb-service/.../entity/*.java` | 12 JPA entities mapping all M04 tables (`Warehouse`, `SupplierStockReceipt`, `InventoryDevice`, `InventoryQualityCheck`, `InventoryRefurbishmentTask`, `InventoryMovement`, `InventoryProductConfig`, `InventoryStockItem`, `InventoryStockMovement`, `InventoryStockTransfer`, `InventoryReservation`, `InventoryReservationItem`) with JSONB checklist/test mapping and versions. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../repository/*.java` | 12 Spring Data JPA repositories with pessimistic-lock queries, store-scoped counts/sums, reservation lookup/expiry reference scan, and native idempotent stock upsert/insert queries. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../mapper/*.java` | `WarehouseMapper`, `DeviceMapper`, `StockMapper`, `ReservationMapper` explicit entity-to-DTO mappers. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../dto/request/*.java`, `.../dto/response/*.java` | Top-level validated request DTO records and response DTO records replacing nested service records; existing JSON field names preserved. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../service/InventoryService.java`, `.../service/InventoryStockService.java`, `.../service/impl/InventoryServiceImpl.java`, `.../service/impl/InventoryStockServiceImpl.java` | Service contracts converted to interfaces with full JPA implementations preserving lifecycle, availability, reservation/commit/release/expiry, quantity receipt/adjustment/transfer/threshold/config behavior and error codes. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../controller/AdminInventoryController.java`, `InternalInventoryController.java`, `InventoryAvailabilityController.java`, `.../test/.../InventoryApiSecurityTest.java` | Controllers rewired to top-level DTOs with `@Valid`; test source updated to new DTO/interface types (not run). | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `services/revocart-inventory-refurb-service/src/main/resources/db/migration/V4__inventory_integrity_constraints.sql` | Device reservation-link check constraint and reservation/availability/stock-movement indexes; no new tables. | C3-02..C3-05 | `IMPLEMENTED` (source) / `NOT VERIFIED` (migration) |
| `docs/modules/module-04-inventory-and-refurbishment-quality.md`, `M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md`, architecture `01`/`03`/`05`, traceability, backlog, work log | Layered M04 implementation, V4 migration and counts updated to 30 migrations / 44 tables. | C3-02..C3-05 | Documentation only; `NOT VERIFIED` |

### 1.7 OD-13 foundation: uniform error envelope and idempotency (2026-12-16)

| File | Change | Status |
|---|---|---|
| All 9 `GlobalExceptionHandler.java` | Added `MethodArgumentTypeMismatchException` handler (8 services) and `ResponseStatusException`/`MaxUploadSizeExceededException` handlers (identity) for a uniform error envelope. | Source-level; `NOT VERIFIED` |
| `services/.../order-fulfillment/.../db/migration/V5__order_idempotency.sql` (new) | `order_idempotency` ledger table for order creation. | Source-level; `NOT VERIFIED` |
| `OrderService.java` | Added idempotency-aware `createInternal(request, idempotencyKey)` overload with replay/conflict handling; backward-compatible `createInternal(request)` retained. | Source-level; `NOT VERIFIED` |
| `InternalOrderController.java` | Accepts `Idempotency-Key` header and forwards it. | Source-level; `NOT VERIFIED` |
| `OrderInternalClient.java` / `CartCheckoutService.java` | Forward checkout idempotency key to order service. | Source-level; `NOT VERIFIED` |

OD-13 remains `PARTIALLY IMPLEMENTED` (error envelope standardized; idempotency foundation in M05+M06). Other ODs remain `UNRESOLVED`.

### 1.6 OD decision resolution documentation (2026-12-16)

| File | Change | Status |
|---|---|---|
| `docs/implementation/OD_DECISION_REGISTER.md` (new) | Full register of OD-01..OD-13: original definitions from `01` §6-§7, why each matters, options, recommended option with reasoning, exact implementation impact, dependencies, approval status. | Documentation only; `NOT VERIFIED` |
| `docs/implementation/OD_APPROVAL_SUMMARY.md` (new) | Concise approval table, grouping by category, independent vs dependent decisions, recommended approval order. | Documentation only; `NOT VERIFIED` |
| `docs/implementation/OD_IMPLEMENTATION_MAPPING.md` (new) | Execution plan mapping each OD to requirements, modules, existing files, proposed components, entity/DTO/migration/API/REST/Kafka/security/doc changes, dependencies. | Documentation only; `NOT VERIFIED` |
| `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md` | Added §11.5 links to the three new OD documents. | Documentation only; `NOT VERIFIED` |

No source code, migrations, APIs, configurations, or tests were changed. No build/test/migration/runtime verification was performed. No commit or push.

### 1.3 Files intentionally not changed

- Pre-existing uncommitted source/config/test changes outside the reporting status references.
- Protected documents: `docs/architecture/Plan RevoCart.md`, `docs/architecture/RevoCart business workflow .pdf`, `docs/development/JWT-KEY-MANAGEMENT.md`, `docs/development/KAFKA-CONSUMER-RELIABILITY.md`, `docs/development/KAFKA-OUTBOX-RECOVERY.md`, and `docs/development/KAFKA-OUTBOX-RETRY.md`.
- Historical audit documents under `docs/audit/` (their runtime statements remain historical evidence).
- Retired M02 module documentation (already deleted in the pre-existing working tree).
- No frontend/Admin UI work.

---

## 2. What Was Not Done

- No `mvn`/Maven Wrapper build, `clean verify`, test, Failsafe/Testcontainers execution, API smoke, or service startup.
- No database migration was applied.
- No commit, push, revert, or branch operation.
- OD-08 direction was approved by the user on 2026-12-16 and implemented at source level; the remaining configurable details (TTL, payment-failure rules, store routing, transfer approvals, alert channels, backfill) were **not** resolved. No other `OPEN BUSINESS DECISION` (OD-01..OD-13) was resolved.
- No timeouts/retries/circuit breakers, error-contract changes, reporting architecture changes, payment/acquisition/notification conflict changes, or catalog health changes were made.

---

## 3. Next Work

### 3.1 Immediate validation limits

The reporting bean change is source-only until an approved execution phase runs:
- application context startup with the reporting profile;
- `ReportingServiceApplicationIT` or an equivalent real-startup test;
- gateway `GET /api/v1/admin/analytics/overview` with an `ADMIN` token;
- per-section degradation checks.

These are **not** requested or performed in Phase C.

### 3.2 Next unblocked work

No other approved expanded functional requirement is immediately codeable without an OD decision. The next implementation candidates remain blocked:

| Candidate | Blocking decision |
|---|---|
| Acquisition product-photos-only + private S3 | OD-02 |
| Remove online offer / face-to-face pricing | OD-01 |
| Buyer notification inbox exclusion | OD-03 |
| Razorpay/refunds/COD/payouts | OD-07 |
| Authoritative stock/reservations/store availability | OD-08 direction approved; source implemented; pending TTL/payment-failure/store-routing/transfer-approval/alert-channel details |
| Supplier master/PO/payments | OD-09 |
| Shipping/returns/GST | OD-10 |
| Catalog variants/media/CMS/reviews/recommendations | OD-11 |
| Kafka/Config Server/ES/S3/reporting architecture | OD-12 |
| API contract/idempotency/immutability/observability/CI | OD-13 |

`CAT-07` wishlist has no OD but is `DEFERRED` until its API/UX contract is defined; it is not invented in Phase C.

### 3.3 Remaining Phase C backlog

All work packages and their dependency/blocker mappings are in `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md` Sections 3 and 5. The critical path is:

1. Verify the OD-08 source implementation (builds, Flyway, reservation concurrency, expiry, cross-service calls); resolve the remaining OD-08 pending details only with an approved business decision.
2. Resolve OD-01/OD-02 before acquisition lifecycle/upload changes.
3. Resolve OD-07 before payments/refunds/COD/payout work.
4. Resolve OD-03/OD-12 before notification delivery/templates/logs/retries.
5. Resolve OD-12/OD-13 before Kafka rollout, Config Server, observability, API contract, idempotency, audit/PII, CI/testing, and deployment work.

---

## 4. Status Summary

| Area | Status |
|---|---|
| Phase C backlog | `IMPLEMENTED` (documentation) |
| Reporting startup wiring | `IMPLEMENTED` (source) / `NOT VERIFIED` (runtime) |
| OD-08 authoritative inventory/reservations | `IMPLEMENTED` (source, layered JPA) / `NOT VERIFIED` (runtime) |
| OD-08 remaining pending details | `BLOCKED` / configurable, not invented |
| Reporting expanded features | `PLANNED` / blocked by OD-12/OD-13 |
| All other OD-blocked work packages | `BLOCKED` |
| Build/test/runtime verification | `NOT VERIFIED` |
| Git commits/pushes | None |

---

## 5. Continuation Change Set — M05–M10, M08 completion and M03 extension (2026-12-16)

All entries are source-level only. Build, automated tests, migrations and runtime/API integration are **`NOT VERIFIED`**.

### 5.1 M05–M10 previously completed in this continuation

| Area | Files / migrations | Status |
|---|---|---|
| M07 Payments | `V3__razorpay_refunds_and_audit.sql`, `RazorpayProperties`, `RazorpayClient`, `PaymentService`, `PaymentController`, `AdminPaymentController`, `PaymentWebhookController`, `InternalRefundController`, `OrderInternalClient`, config/gateway | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M09 Support/notifications | `V3__returns_warranty_notifications.sql`, `NotificationProperties`, `NotificationService`, `NotificationDeliveryService`, `NotificationAdminController`, `ReturnsService/Controller`, `WarrantyService/Controller`, `OrderInternalClient`, `PaymentInternalClient`, removed buyer inbox controller | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M05 Pricing/checkout | `V3__pricing_coupons_shipping_gst.sql`, `PricingService`, `PricingController`, `CartCheckoutService`, `CartController`, GST/tax/coupons/shipping/pickup | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M06 Orders/fulfillment/GST | `V4__fulfillment_partial_cancel_gst_invoices.sql`, `FulfillmentService`, `InvoiceService`, `FulfillmentController`, `InternalGstReportController`, `PaymentInternalClient`, `PricingInternalClient`, `OrderService` updates | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M10 Reporting | `V2__report_snapshots.sql`, `ReportExportService`, `BusinessReportService`, `AdminBusinessReportController` | `IMPLEMENTED` (source) / `NOT VERIFIED` |

### 5.2 M08 completion in this turn

| File | Change | Status |
|---|---|---|
| `services/revocart-operations-service/src/main/resources/db/migration/V5__procurement_content_shipping_checklists.sql` | Supplier master, POs/items/receipts/payments, media assets, banners, campaigns, homepage sections/items, courier providers/regions/tracking events, inspection checklists/items/inspections, acquisition corrections. | `IMPLEMENTED` (source) / `NOT VERIFIED` (migration) |
| `.../service/SupplierProcurementService.java`, `controller/SupplierProcurementController.java` | Supplier CRUD/status/history; PO create/approve/cancel/list; partial receipts with idempotency and M04 supplier-stock integration; supplier payments/reconciliation; procurement report + internal stats. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../service/MediaContentService.java`, `controller/MediaContentController.java` | Media upload/metadata/category/visibility, public/private controlled content access, reference protection on delete; banners, campaigns, homepage sections/items, ordering, scheduling and activation logic, public homepage rendering. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../service/CourierService.java`, `controller/CourierController.java` | Provider CRUD/activation, env-referenced credentials, region cost/ETA configuration, rule/preferred/admin-override selection, manual and signed-webhook tracking history. Live provider polling remains `BLOCKED`/`NOT VERIFIED` pending provider API contract and credentials. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../service/InspectionChecklistService.java`, `controller/InspectionChecklistController.java` | Category checklists, dynamic questions/response types, versioning, activation, inspection recording with checklist version snapshot, PASSED/FAILED/NEEDS_FURTHER_REVIEW outcomes. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../service/AcquisitionUploadService.java`, `SellingRequestService.uploadAttachment` | Photo-only validation enforced for JPEG/PNG/WebP images; PDF/documents/identity files rejected. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../service/SellingRequestService.java`, `AcquisitionReportService.java`, `controller/AdminSellingRequestController.java` | Removed automatic inventory intake on COMPLETED; added explicit idempotent `POST /api/v1/admin/selling-requests/{id}/inventory-intake`; append-only correction endpoints; PDF/XLSX acquisition report exports. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../client/InventoryInternalClient.java`, M04 `InternalInventoryController.java` | Internal supplier-stock endpoint and client with timeouts. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../security/SecurityConfig.java`, `application.yml`; gateway `application.yml` | Public homepage/media routes, shipping webhook token, gateway routes for procurement/content/courier/checklist/media paths. | `IMPLEMENTED` (source) / `NOT VERIFIED` |

### 5.3 M03 extension in this turn

| File | Change | Status |
|---|---|---|
| `services/revocart-catalog-search-service/src/main/resources/db/migration/V5__catalog_attributes_variants_media_recommendations.sql` | Product attributes/values, variants, media, recommendation rules, compare price/model columns. | `IMPLEMENTED` (source) / `NOT VERIFIED` (migration) |
| `.../service/CatalogExtService.java`, `controller/CatalogExtController.java` | Admin attributes, variants, media; search by category/brand/model/price/discount/attributes/variant SKU with sorting; rule-based homepage/product/cart recommendations; public endpoints. | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| `.../security/SecurityConfig.java`; gateway `application.yml` | Public recommendation paths and gateway route updates. | `IMPLEMENTED` (source) / `NOT VERIFIED` |

### 5.4 Documentation updates in this continuation

- `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md`: appended continuation status table.
- `docs/modules/module-08-repair-store-and-workforce.md`, `docs/modules/module-03-product-catalog-and-search.md`: appended continuation status notes.
- `docs/traceability/REQUIREMENTS_TRACEABILITY.md`: appended continuation traceability notes.

### 5.5 Still partial / not implemented after this turn

- M01: Super Admin privilege flag, permission groups/overrides/effective permissions/cache/preview, Admin MFA/recovery codes, password recovery/rules/history/expiry, configurable lockout, buyer export/audit remain `NOT IMPLEMENTED`/`BLOCKED` (OD-04/05/06).
- M04: reservation TTL/late-payment/payment-failure/transfer-approval/alert recipients/backfill remain `BLOCKED`; review of concurrency edges not runtime verified.
- M05/M06/M07/M09/M10: implemented sources need runtime verification; edge-case compensation and reconciliation reviews remain `PARTIALLY IMPLEMENTED` / `NOT VERIFIED`.
- Kafka: only existing M01 outbox/StaffOffboarded producer/consumer exists; domain-event outbox/producers/consumers/DLT rollout across M03–M10 is `NOT IMPLEMENTED` (OD-12/OD-13).
- Store availability/delivery/pickup filters in M03 search are `NOT IMPLEMENTED` because no approved cross-service search contract or serviceability rule exists.
- M08 face-to-face pricing versus legacy online offer/accept flow remains `PARTIALLY IMPLEMENTED` and is flagged for business-decision confirmation; live courier polling is blocked on provider API contract/credentials.

## M03 Catalog Layered Refactor (2026-12-16)
- Refactored M03 to consistent layered architecture while retaining JdbcTemplate.
- Extracted nested records into dedicated DTO classes under dto/request and dto/response.
- Created CatalogRepository, CatalogExtRepository, WishlistRepository with all SQL/data access.
- Created CatalogMapper, CatalogExtMapper, WishlistMapper for ResultSet/DTO conversions.
- Split CatalogService, CatalogExtService, WishlistService into interfaces plus impl classes under service/impl.
- Controllers updated to use dedicated DTOs and service interfaces; business logic and API contracts preserved.
- No builds, tests, migrations, or service starts performed.

## M05 Pricing & Checkout Layered Refactor (2026-12-16)
- Refactored M05 to consistent layered architecture while retaining JdbcTemplate.
- Extracted nested request/response records into dedicated DTO classes under dto/request and dto/response.
- Created PricingRepository and CartCheckoutRepository with all SQL/data access and business logic.
- Created PricingMapper and CartMapper for ResultSet/DTO mapping.
- Split PricingService and CartCheckoutService into interfaces plus impl classes under service/impl.
- Controllers updated to use dedicated DTOs and service interfaces; pricing, GST, coupon, shipping, checkout rules preserved.
- No builds, tests, migrations, or service starts performed.
