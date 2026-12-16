# RevoCart Open Decisions — Implementation Mapping

**Document:** `docs/implementation/OD_IMPLEMENTATION_MAPPING.md`
**Date:** 2026-12-16
**Status:** Analysis/documentation only. No source code, migration, API, or configuration changed. This document is the execution plan after decisions are approved.

## OD-01 — Acquisition pricing (face-to-face vs legacy online offer)

- **Requirements unlocked:** BM-06, ACQ-07, ACQ-08, ACQ-09, ACQ-11, ACQ-12, ACQ-13, ACQ-14, D-02.
- **Affected modules:** M08, M07, M09, M04, M10.
- **Existing source files:** `services/revocart-operations-service/.../service/SellingRequestService.java`, `.../controller/AdminSellingRequestController.java`, `.../service/AcquisitionReportService.java`, M07 payment recording, M09 notification calls.
- **New components (proposed):** migration to add `PRICED`/`COLLECTION_PENDING` status and archive offer columns; in-person pricing record entity/DTO.
- **Entity/DTO changes:** `selling_requests` offer columns become nullable/read-only; status enum update; new collection/payment recording DTO.
- **Migration changes:** add status value; archive script for existing offer rows.
- **API changes:** remove/disable admin offer endpoint and buyer offer/accept/decline endpoints; add in-person pricing recording endpoint.
- **REST/Kafka:** M08→M07 payment recording (existing); optional acquisition pricing event (OD-12).
- **Security:** admin-only pricing recording; buyer cannot accept/decline remotely.
- **Documentation:** module-08, traceability, workflow diagrams.
- **Dependencies:** OD-10, OD-13.

## OD-02 — Acquisition uploads (photo-only + private S3)

- **Requirements unlocked:** ACQ-02, ACQ-03, ACQ-04, SEC-06, D-01.
- **Affected modules:** M08, M04, M09, storage.
- **Existing source files:** `services/revocart-operations-service/.../service/AcquisitionUploadService.java`, `.../service/MediaContentService.java`.
- **New components (proposed):** S3/MinIO client adapter, signed-URL service, migration of local files.
- **Entity/DTO changes:** `selling_request_attachments` (reject DOCUMENT type), `media_assets` (storage_key update).
- **Migration changes:** data migration from local FS to S3; update storage_key values.
- **API changes:** upload validation (photo-only), signed-URL download endpoint.
- **REST/Kafka:** none new.
- **Security:** private buckets, signed URLs with expiry, ownership checks, optional magic-byte validation.
- **Documentation:** module-08, architecture data-flow.
- **Dependencies:** OD-11, OD-13.

## OD-03 — Notifications exclusion (buyer inbox)

- **Requirements unlocked:** BM-07, NOT-02, ACQ-13, ACQ-14, D-03.
- **Affected modules:** M09, M06, M07, M08, M01, M10.
- **Existing source files:** M09 `NotificationService`, `NotificationController`, `NotificationDeliveryService`; M06/M07/M08 notification callers.
- **New components (proposed):** email/SMS delivery adapter, template engine, delivery log table, retry/DLT handler.
- **Entity/DTO changes:** `notifications` remove `is_read`/`read_at` (or keep admin-only); add `notification_templates`, `notification_delivery_logs`.
- **Migration changes:** drop buyer inbox columns (after archive); add template/delivery tables.
- **API changes:** remove buyer list/unread/mark-read/read-all endpoints; keep internal create; add delivery status endpoints (admin).
- **REST/Kafka:** notification delivery events (OD-12).
- **Security:** admin-only notification views; PII handling for email/phone.
- **Documentation:** module-09, traceability.
- **Dependencies:** OD-12 (delivery provider), OD-13 (error contract).

## OD-04 — Super Admin privilege

- **Requirements unlocked:** IDN-08, SEC-12.
- **Affected modules:** M01, gateway, all services.
- **Existing source files:** M01 `UserAccount`, `AuthServiceImpl`, `UserProfileService`, admin controllers, JWT claims, `AdminLockoutGuard`.
- **New components (proposed):** super-admin bootstrap command, permission group `SUPER_ADMIN` (depends on OD-05).
- **Entity/DTO changes:** `user_accounts` add `is_super_admin` or group membership; user response DTO.
- **Migration changes:** add column/group tables; backfill existing admin.
- **API changes:** super-admin-only endpoints; bootstrap flag.
- **REST/Kafka:** permission-changed event (optional, OD-12).
- **Security:** last-super-admin guard; `@PreAuthorize` for super-admin operations.
- **Documentation:** module-01, architecture.
- **Dependencies:** OD-05.

## OD-05 — Permissions and caching

- **Requirements unlocked:** IDN-07, IDN-09, IDN-16, SEC-01, SEC-02, RPT-06.
- **Affected modules:** M01, all services, gateway.
- **Existing source files:** M01 permission entities/repos, `JwtTokenProvider`, admin permission controllers, gateway `RevocartJwtAuthenticationConverter`.
- **New components (proposed):** `permission_groups`, `group_permissions`, `user_permission_groups`, `user_permission_overrides` tables; Redis cache layer; effective permission calculator; preview/impact endpoints.
- **Entity/DTO changes:** group CRUD DTOs, override DTOs, effective permission preview DTO, impact preview DTO.
- **Migration changes:** new tables; seed default groups; migrate legacy flat permissions.
- **API changes:** group/override CRUD, effective permission preview, impact preview.
- **REST/Kafka:** cross-service enforcement via JWT `permissions` claim; optional permission-changed event.
- **Security:** explicit deny precedence; cache invalidation; token version bump.
- **Documentation:** module-01, architecture security.
- **Dependencies:** OD-04, OD-06, OD-13.

## OD-06 — MFA, password, and lockout

- **Requirements unlocked:** IDN-10, IDN-11, IDN-12, IDN-13, SEC-07.
- **Affected modules:** M01, M09, gateway.
- **Existing source files:** M01 `AuthServiceImpl`, `UserProfileServiceImpl`, `UserController`; M09 OTP delivery (proposed).
- **New components (proposed):** TOTP secret management, recovery code generator, password history service, lockout service, reset flow.
- **Entity/DTO changes:** `user_mfa_secrets`, `recovery_codes`, `password_history`, lockout columns on `user_accounts`.
- **Migration changes:** new tables/columns; backfill.
- **API changes:** MFA setup/verify/disable, recovery code use, password reset request/confirm, admin unlock.
- **REST/Kafka:** M01→M09 OTP delivery (REST, existing pattern).
- **Security:** encrypted TOTP secrets at rest; rate limits; secure reset tokens.
- **Documentation:** module-01.
- **Dependencies:** OD-05, OD-03/OD-12 (delivery), OD-13.

## OD-07 — Payments, refunds, and COD

- **Requirements unlocked:** PAY-03..PAY-10, ORD-05, CHK-10, SEC-09, RPT-05.
- **Affected modules:** M07, M06, M05, M08, M10.
- **Existing source files:** M07 `PaymentService`, `PaymentController`, `PaymentWebhookController`, `InternalRefundController`, `RazorpayClient`/`Properties`; M06 `OrderService`, `FulfillmentService`; M05 `CartCheckoutService`.
- **New components (proposed):** payment provider abstraction, webhook signature verifier, refund service, reconciliation service, COD handler.
- **Entity/DTO changes:** `purchase_payments` (gateway fields, idempotency key), `payment_refunds`, `reconciliation_records`, `cod_orders`.
- **Migration changes:** add columns/tables.
- **API changes:** Razorpay order create/verify, webhook handler, refund endpoints, COD endpoints.
- **REST/Kafka:** M07→M06 payment-confirmed (existing); payment status events (OD-12).
- **Security:** HMAC webhook verification, idempotency key validation.
- **Documentation:** module-07, module-06.
- **Dependencies:** OD-10, OD-12, OD-13.

## OD-08 — Inventory/store/stock (pending details)

- **Requirements unlocked:** INV-13..INV-17, CHK-11, OPS-01/02, CAT-11 (details).
- **Affected modules:** M04, M03, M05, M06, M08.
- **Existing source files:** M04 `InventoryStockService`, `InventoryService`, `ReservationExpiryJob`, `InternalInventoryController`; M05 `CartCheckoutService`, `InventoryInternalClient`; M06 `OrderService`, `InventoryInternalClient`.
- **New components (proposed):** store serviceability contract (M05↔M04), transfer approval workflow (if approved), low-stock notification adapter (OD-03).
- **Entity/DTO changes:** reservation (TTL value), transfer (approval status if approved), threshold (recipient config).
- **Migration changes:** transfer approval column (if approved); no new tables for TTL (property-based).
- **API changes:** store-filtered availability/reservation (already supported in M04); M05 to pass storeId (pending rule).
- **REST/Kafka:** M04 availability/reservation (existing); optional stock events (OD-12).
- **Security:** admin-only stock operations (existing).
- **Documentation:** module-04, M04 plan, architecture.
- **Dependencies:** OD-03, OD-07, OD-10.

## OD-09 — Supplier data depth

- **Requirements unlocked:** BM-05, INV-10, INV-11, INV-12, PAY-09.
- **Affected modules:** M04, M07, M08, M10.
- **Existing source files:** M08 `SupplierProcurementService`, `SupplierProcurementController`; M04 `InternalInventoryController` (supplier-stock endpoint); M07 payment recording.
- **New components (proposed):** supplier master entity, PO entity, reconciliation report (partially present in M08).
- **Entity/DTO changes:** suppliers, purchase_orders, purchase_order_items, receipts, supplier_payments, reconciliation (partially present).
- **Migration changes:** new tables (partially present in M08 V5).
- **API changes:** supplier/PO/receipt/payment endpoints (partially present).
- **REST/Kafka:** M08→M04 stock intake (existing); M08→M07 payment recording (existing).
- **Security:** admin-only (existing).
- **Documentation:** module-04, module-08.
- **Dependencies:** OD-07, OD-13.

## OD-10 — Shipping, courier, returns, warranty, GST

- **Requirements unlocked:** CHK-05..CHK-09, ORD-06..ORD-09, OPS-02, ACQ-05, CAT-08, RPT-05.
- **Affected modules:** M05, M06, M07, M08, M09, M10.
- **Existing source files:** M08 `CourierService`, `CourierController`; M06 `FulfillmentService`, `InvoiceService`; M09 `ReturnsService`, `WarrantyService`.
- **New components (proposed):** shipping zone/rate tables, shipment entity, tracking webhook handler, return/warranty workflow finalization, GST invoice numbering.
- **Entity/DTO changes:** shipping_zones, shipping_rates, shipments, tracking_events, returns, return_items, warranties, gst_invoices, credit_notes.
- **Migration changes:** new tables (partially present).
- **API changes:** shipping quote, shipment create/tracking, tracking webhook, returns, warranty, invoice endpoints.
- **REST/Kafka:** M06↔M08 courier (existing provider config); shipment/tracking/return events (OD-12).
- **Security:** admin-only config; buyer ownership for returns.
- **Documentation:** module-05, module-06, module-08, module-09, module-10.
- **Dependencies:** OD-07, OD-08 (serviceability).

## OD-11 — CMS, media, and recommendations

- **Requirements unlocked:** CAT-04, CAT-05, CAT-06, CAT-08, CAT-09, CAT-10.
- **Affected modules:** M03, M08.
- **Existing source files:** M03 `CatalogExtService`, `CatalogExtController`; M08 `MediaContentService`, `MediaContentController`.
- **New components (proposed):** admin configuration contract for recommendation rules and homepage scheduling (mostly present); finalization only.
- **Entity/DTO changes:** attributes, attribute_values, variants, product_media, recommendation_rules, media_assets, banners, campaigns, homepage_sections, homepage_items (present).
- **Migration changes:** V5 migrations (present).
- **API changes:** admin CRUD/activation (present); finalize contracts.
- **REST/Kafka:** none new.
- **Security:** admin-only config; public homepage/media content (present).
- **Documentation:** module-03, module-08.
- **Dependencies:** OD-02, OD-13.

## OD-12 — Kafka, Config Server, Elasticsearch, reporting

- **Requirements unlocked:** ARCH-05, ARCH-06, ARCH-08, ARCH-11, ARCH-12, ARCH-15, RPT-01..RPT-05, D-04, D-05, D-08.
- **Affected modules:** all services, gateway, eureka, M03, M10.
- **Existing source files:** M01 outbox (`OutboxService`, `OutboxRelayScheduler`, `StaffOffboardedConsumer`, `ProcessedEvent`); M10 `RestClientConfig`.
- **New components (proposed):** outbox tables/entities/repos/schedulers per service (following M01 pattern); Config Server module; ES projection or dependency removal; reporting resilience.
- **Entity/DTO changes:** outbox_events, processed_events per service (proposed).
- **Migration changes:** outbox/processed tables per service (proposed).
- **API changes:** outbox admin APIs per service (proposed).
- **REST/Kafka:** domain events for orders, inventory, payments, procurement, acquisition, returns, warranty, notifications, reporting (proposed).
- **Security:** service-to-service auth (OD-05/D-05); Kafka TLS/SASL/ACLs (proposed).
- **Documentation:** architecture 03/07, module docs.
- **Dependencies:** OD-05, OD-13.

## OD-13 — API, testing, CI, observability

- **Requirements unlocked:** API-01..API-10, SEC-04..SEC-10, TST-01..TST-09, OBS-01..OBS-06, ARCH-10, ARCH-14, ARCH-16, INV-17, CHK-04, PAY-10, ACQ-11/12, SUP-03/04.
- **Affected modules:** all services, gateway, CI/CD.
- **Existing source files:** global exception handlers, actuator config, correlation ID filters.
- **New components (proposed):** uniform error envelope, idempotency filter/store, Failsafe rollout, GitHub Actions workflows, JaCoCo, Spotless/Google Java Format, Prometheus registry, OTel, JSON log encoder.
- **Entity/DTO changes:** idempotency_keys table (proposed).
- **Migration changes:** idempotency_keys table (proposed).
- **API changes:** uniform success/error envelope; idempotency key handling.
- **REST/Kafka:** idempotency applies to mutating REST APIs.
- **Security:** CORS least privilege, trusted proxy/XFF, TLS, Swagger/actuator exposure controls.
- **Documentation:** architecture 04, module docs, CI docs.
- **Dependencies:** OD-05, OD-12.

## Cross-reference: existing implementation already done (NOT VERIFIED)
- M04 authoritative inventory (OD-08 direction): V3/V4 migrations, `InventoryStockService`, `InventoryService`, controllers, `ReservationExpiryJob`.
- M08 media/homepage/courier/checklists/procurement: V5 migration, `MediaContentService`, `CourierService`, `InspectionChecklistService`, `SupplierProcurementService`.
- M03 catalog extension: V5 migration, `CatalogExtService`, `CatalogExtController`.
- M07/M09/M05/M06/M10: V3/V4/V2 migrations and services.
- M01 outbox/DLT: `OutboxService`, `OutboxRelayScheduler`, `StaffOffboardedConsumer`, `ProcessedEvent`.

All runtime/build/migration status remains `NOT VERIFIED`.
