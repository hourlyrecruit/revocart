# 03 - Data Ownership, Events & Distributed Workflows

**Document Status (verified against repository 2026-12-17, including M07 V3/V4 and current 46-migration/113-table counts):** Implemented backend **source baseline** reconciled against expanded approved scope. Nine PostgreSQL databases and 46 Flyway migrations define 113 tables across 9 service databases; reporting owns `report_snapshots` (1 table). No cross-service table access, foreign keys, or shared JPA entities. All baseline behavior is evidence-labeled; expanded gaps are `PLANNED`/`CONFIGURED ONLY`/`OPEN BUSINESS DECISION`.

**Execution status:** Source verification plus fresh payment checks on 2026-12-17: 8 payment-service tests and 8 shared idempotency-filter tests passed, and the live COD retry flow passed. Other runtime areas remain **`NOT VERIFIED`**. Prior audit results are historical evidence (2026-12-15): reporting startup failure (`RestClient.Builder` missing), payments were simulated/direct-recorded at that time (M07 V3/V4 now add COD/Razorpay/refunds/webhooks/idempotency), internal `RestClient` calls lacked configured timeouts/retries/circuit breakers, and several error-contract defects existed.

**Companion documents:** architecture overview/D-OD register `01`; API/security `02`; evidence matrix `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; ERDs `05-service-erds.md`; sequence diagrams `06-critical-workflow-sequence-diagrams.md`; data/external flows `07-data-flow-and-external-integrations.md`.

---

## 1. Database-per-Service Ownership

Every service owns one PostgreSQL database created by `docker/postgres/init-databases.sql` (9 databases) and its `src/main/resources/db/migration` Flyway migrations. Cross-service references are opaque UUIDs/references resolved via internal APIs.

| Service | Database | Flyway migrations (implemented) | Tables owned (count) |
|---|---|---|---|
| M01 identity | `revocart_identity` | `V1__init_identity_tables.sql`; `V2__init_sessions_and_audit.sql`; `V3__seed_public_roles_and_base_permissions.sql`; `V4__enforce_immutable_audit_logs.sql`; `V5__seed_role_permissions_and_admin_defaults.sql`; `V6__add_outbox_retry_tracking.sql`; `V7__add_outbox_replay_audit_and_permissions.sql`; `V8__consolidate_public_roles.sql`; `V9__permission_groups_and_overrides.sql`; `V10__mfa_password_lockout.sql`; `V11__grant_admin_all_permissions.sql` | `user_accounts`, `roles`, `user_roles`, `permissions`, `role_permissions`, `user_permissions`, `permission_groups`, `user_permission_groups`, `group_permissions`, `refresh_sessions`, `otp_challenges`, `user_mfa_secrets`, `recovery_codes`, `password_history`, `identity_audit_logs`, `outbox_events`, `processed_events`, `outbox_replay_audit` (18) |
| M03 catalog | `revocart_catalog_search` | `V1__initial_schema.sql` (`SELECT 1`); `V2__catalog_products.sql`; `V3__remove_catalog_stock_authority.sql`; `V4__wishlist.sql`; `V5__catalog_attributes_variants_media_recommendations.sql` | `catalog_products`, `product_attributes`, `product_attribute_values`, `product_variants`, `product_media`, `recommendation_rules`, `wishlist_items` (7) |
| M04 inventory | `revocart_inventory_refurb` | `V1__initial_schema.sql` (`SELECT 1`); `V2__inventory_management.sql`; `V3__inventory_authority_and_reservations.sql`; `V4__inventory_integrity_constraints.sql` | `warehouses`, `supplier_stock_receipts`, `inventory_devices`, `inventory_quality_checks`, `inventory_refurbishment_tasks`, `inventory_movements`, `inventory_product_configs`, `inventory_stock_items`, `inventory_stock_movements`, `inventory_stock_transfers`, `inventory_reservations`, `inventory_reservation_items` (12) |
| M05 pricing/checkout | `revocart_pricing_checkout` | `V1__initial_schema.sql` (`SELECT 1`); `V2__cart_and_checkout.sql`; `V3__pricing_coupons_shipping_gst.sql` | `carts`, `cart_items`, `checkout_idempotency`, `coupons`, `coupon_redemptions`, `promotion_rules`, `shipping_zones`, `shipping_rates`, `tax_configurations`, `gst_registration` (10) |
| M06 orders | `revocart_order_fulfillment` | `V1__initial_schema.sql` (`SELECT 1`); `V2__orders.sql`; `V3__order_inventory_reservations.sql`; `V4__fulfillment_partial_cancel_gst_invoices.sql`; `V5__order_idempotency.sql`; `V6__outbox_events.sql` | `orders`, `order_items`, `order_status_history`, `order_idempotency`, `order_cancellations`, `order_cancellation_items`, `order_shipments`, `order_shipment_items`, `gst_invoices`, `gst_invoice_items`, `gst_credit_notes`, `gst_debit_notes`, `outbox_events` (13) |
| M07 payments | `revocart_payments` | `V1__initial_schema.sql` (`SELECT 1`); `V2__payments.sql`; `V3__razorpay_refunds_and_audit.sql`; `V4__payment_idempotency_history.sql` | `purchase_payments`, `selling_payments`, `payment_refunds`, `payment_webhook_events`, `payment_audit_logs` (5) |
| M08 operations | `revocart_operations` | `V1__initial_schema.sql` (`SELECT 1`); `V2__store_and_appointments.sql`; `V3__appointment_visit_type_request.sql`; `V4__selling_requests.sql`; `V5__procurement_content_shipping_checklists.sql`; `V6__outbox_events.sql` | `stores`, `appointments`, `appointment_history`, `selling_requests`, `selling_request_status_history`, `selling_request_messages`, `selling_request_attachments`, `selling_request_audit_logs`, `acquisition_inspections`, `acquisition_corrections`, `inspection_checklists`, `inspection_checklist_items`, `suppliers`, `supplier_payments`, `purchase_orders`, `purchase_order_items`, `purchase_order_receipts`, `purchase_order_receipt_items`, `courier_providers`, `courier_service_regions`, `courier_tracking_events`, `banners`, `campaigns`, `homepage_sections`, `homepage_section_items`, `media_assets`, `outbox_events` (27) |
| M09 support/notifications | `revocart_support_notification` | `V1__initial_schema.sql` (`SELECT 1`); `V2__notifications_and_support.sql`; `V3__returns_warranty_notifications.sql`; `V4__drop_notification_inbox_columns.sql`; `V5__processed_events.sql` | `notifications`, `support_tickets`, `support_ticket_messages`, `processed_events`, `notification_templates`, `notification_template_versions`, `notification_template_audit`, `notification_preferences`, `notification_deliveries`, `notification_admin_recipients`, `returns`, `return_items`, `return_inspections`, `return_policies`, `return_refunds`, `warranty_policies`, `warranty_entitlements`, `warranty_claims`, `warranty_claim_events`, `warranty_appointments` (20) |
| M10 reporting | `revocart_reporting` | `V1__initial_schema.sql` (`SELECT 1`); `V2__report_snapshots.sql` | `report_snapshots` (1) |

### 1.1 Role Data Migration Note

Identity V1/V3/V5 are historical migrations retained for Flyway immutability and contain legacy references (including `PARTNER` seed and retired-module permission codes). `V8__consolidate_public_roles.sql` migrates existing `PARTNER` role assignments to `BUYER`, deletes `PARTNER` role mappings/role, enforces `CHECK (code IN ('ADMIN','BUYER'))`, and updates the `BUYER` description. New environments execute all migrations and end with exactly `ADMIN` and `BUYER` roles. Legacy permission rows for retired modules remain in `permissions` table (no active service consumers).

### 1.2 Seed Data

- `catalog_products`: 8 seed products (`NEW`/`REFURBISHED` only) in catalog V2.
- `warehouses`: default `MAIN-WH` in inventory V2.
- `stores`: 3 seed stores (`RC-MUM-ANH`, `RC-BLR-IND`, `RC-DEL-CP`) in operations V2.
- Identity V3/V5/V7 seed roles, permission codes, and ADMIN default role-permission mappings.
- No seeded admin account: operator runs one-time `--bootstrap-admin` (see `02`/`04`).

### 1.3 Inventory Schema Highlights (M04 V2)

- `warehouses`: code unique, name, address, active flag; V3 adds `location_type IN ('WAREHOUSE','STORE')` and nullable logical `store_id` (M08 reference, unique when present).
- `supplier_stock_receipts`: unique `receipt_reference`, `supplier_name`, optional `supplier_invoice_reference`, FK `warehouse_id`, `received_by`, notes, `total_units > 0`.
- `inventory_devices`: unique `unit_code`; `source_type IN ('SUPPLIER_STOCK','CUSTOMER_ACQUISITION')`; `supplier_receipt_id` FK / unique `selling_request_id`; customer/reference fields; `catalog_product_id`/`sku`; device identity fields (`device_category`, `brand`, `model`, `variant`, `storage`, `purchase_year`); case-insensitive unique partial indexes on `imei` and `serial_number`; `acquisition_cost >= 0`, currency; `condition_grade IN ('NEW','USED','GRADE_A','GRADE_B','GRADE_C','SCRAP')`; inspection fields; `condition_checklist JSONB NOT NULL DEFAULT '{}'`; `quality_status IN ('PENDING','PASSED','FAILED')`; `refurbishment_status IN ('NOT_REQUIRED','REQUIRED','IN_PROGRESS','COMPLETED')`; `status IN ('INTAKE_PENDING','REFURBISHMENT_REQUIRED','REFURB_IN_PROGRESS','QUALITY_APPROVAL','AVAILABLE','RESERVED','SOLD','SCRAPPED')`; warehouse FK; V3 reservation linkage (`reserved_by_reservation_id`, `reserved_at`); audit fields; optimistic `version`; check constraints require selling_request_id for acquisitions and supplier_receipt_id for supplier stock.
- `inventory_quality_checks`: `check_type`, `result IN ('PASS','FAIL')`, notes, `checked_by`, `checked_at`.
- `inventory_refurbishment_tasks`: `task_type`, `status IN ('IN_PROGRESS','COMPLETED','CANCELLED')`, `assigned_to`, notes, `created_by`, start/completion fields.
- `inventory_movements`: `movement_type`, from/to status/warehouse, reference type/id, details, actor id/role, timestamp (append-only history by convention, not DB-enforced immutable).

### 1.4 Acquisition Schema Highlights (M08 V4 + V2/V3)

- `selling_requests`: unique `request_reference`, `customer_id`, `status`, device fields (`device_category`, `brand`, `model`, `variant`, `storage`, `purchase_year`, `imei_serial`, `condition_checklist JSONB`, `accessories`, `customer_notes`), visit fields (`visit_type IN ('HOME_VISIT','STORE_VISIT')`, `preferred_store_id`, preferred date/start/end, address fields; check requires store for STORE_VISIT), customer contact fields, `customer_visible_message`, `internal_notes`, offer fields (`offer_amount`, currency, notes, made_at/by, `offer_version`, `customer_decision IN ('ACCEPTED','DECLINED')`, decision_at/note), inspection fields (timestamps, inspected_by, result, findings, tests JSONB, photos JSONB), collection fields (`collected_by/at`, `collection_receipt`), rejection/cancellation reasons, timestamps.
- `selling_request_status_history`: from/to status, customer-visible description (NOT NULL), internal note, actor id/role, timestamp.
- `selling_request_messages`: author id/role, `visibility IN ('CUSTOMER','INTERNAL')`, message, timestamp.
- `selling_request_attachments`: uploader id/role, `attachment_type IN ('IMAGE','DOCUMENT')`, original filename, content type, size > 0, unique `storage_key`, timestamp.
- `selling_request_audit_logs`: action, actor id/role, details, timestamp (no DB immutability trigger).
- `appointments` (V2 + V3 columns): unique `selling_request_id`, `customer_id`, store FK for store visits, visit type, scheduled start/end with end > start, status `SCHEDULED/COMPLETED/CANCELLED/MISSED`, address fields, notes, reschedule count, cancellation reason, created/updated by, labels (`selling_request_reference`, `customer_name`, `customer_phone`).
- `appointment_history`: appointment FK, event, previous/new start/store, reason, actor id/role, occurred_at.
- `stores`: code unique, contact/address, working days, open/close times, slot duration, max bookings/slot, optional lat/long, active flag.

### 1.5 Payment Schema Highlights (M07 V2–V4)

- `purchase_payments`: unique `payment_reference`, `order_id`/`order_number`/`user_id` (logical references, no cross-service FK), amount/currency, method, `status CHECK IN ('PROCESSING','PAID_PENDING_CONFIRMATION','SUCCESS','FAILED','PENDING_COD','PARTIALLY_REFUNDED','REFUNDED')`, `gateway_reference`, `gateway_order_id`, `gateway_payment_id`, `gateway_signature`, `idempotency_key VARCHAR(120)`, `paid_at`, failure_reason, timestamps.
  - V3 added the gateway/COD/idempotency columns, the unique index `uq_purchase_payments_user_idempotency`, the immutable audit trigger, and the refund/webhook/audit tables.
  - V4 `payment_idempotency_history.sql` drops `uq_purchase_payments_user_idempotency` and adds the non-unique partial index `idx_purchase_payments_user_idempotency` on `(user_id, idempotency_key, created_at DESC) WHERE idempotency_key IS NOT NULL`. This lets a retry after `FAILED` keep the old row and insert a new row with the same key. The repository lookup selects the latest row by `created_at DESC, id DESC`; a non-`FAILED` row is replayed.
- `selling_payments`: unique `payment_reference`, `selling_request_id`/reference, `customer_id`, amount/currency, method, `status CHECK IN ('COMPLETED','FAILED')`, `provider_reference` (currently admin-entered or `SIM-...`), failure_reason, `recorded_by`, timestamps. No idempotency key.
- `payment_refunds`: unique `refund_reference`, `payment_id` FK, `order_id`, `user_id`, amount/currency, reason, `status CHECK IN ('PROCESSING','COMPLETED','FAILED')`, `gateway_refund_id`, `idempotency_key` (unique per `payment_id`), `failure_reason`, `created_by`, timestamps.
- `payment_webhook_events`: provider/event_id unique pair, event type, payload, signature flag, `processing_status CHECK IN ('PROCESSED','IGNORED','FAILED')`, failure reason, received/processed timestamps.
- `payment_audit_logs`: payment/refund references, action, actor, details, timestamp; `trg_payment_audit_immutable` rejects UPDATE/DELETE.

### 1.6 Cart/Order/Schema Notes

- M05 owns only `carts` (unique `customer_id`) and `cart_items` (cart FK, product UUID, denormalized sku/name/brand/image/product_type/unit_price/currency/quantity, unique `(cart_id, product_id)`). There is no checkout-session, reservation, or snapshot table in M05; order item snapshots are stored in M06 `order_items`. **Reservations are owned by M04** (`inventory_reservations`/`inventory_reservation_items`).
- M06 `orders`: unique `order_number`, `user_id`, `status`, subtotal/shipping_fee/total/currency, shipping address fields, timestamps; V3 adds `reservation_reference` (nullable, unique when present). `order_items` denormalizes product snapshot/price/quantity/line_total; `order_status_history` stores from/to status, actor id/role, note, occurred_at.
- M03 `catalog_products`: unique sku, name/brand/category/description, `product_type IN ('NEW','REFURBISHED')`, price >= 0, currency, image_url, specs TEXT, `status IN ('ACTIVE','INACTIVE')`, featured flag, timestamps. V3 drops `stock_quantity`; M04 is the single stock authority (`IMPLEMENTED` source, OD-08 direction approved; runtime `NOT VERIFIED`).
- M04 `inventory_stock_items`, `inventory_stock_movements`, `inventory_stock_transfers`, `inventory_reservations`, `inventory_reservation_items`, `inventory_product_configs` and device `RESERVED`/`SOLD` statuses implement authoritative stock, reservations/expiry, transfers and low-stock queries. Store mapping is `warehouses.store_id` (logical M08 reference).
- M09 `notifications`, `support_tickets` (reference unique, status `OPEN/IN_PROGRESS/RESOLVED/CLOSED`, resolved_at), `support_ticket_messages` (ticket FK, author, role, message, internal flag). There is no support status-history table despite earlier module text; history is not modeled.

---

## 2. State Machines & Status Models

### 2.1 Acquisition Lifecycle (`AcquisitionStatus`, M08) — `IMPLEMENTED` baseline with conflict

Current implementation includes online offer/accept/decline states (`OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED`) which conflict with approved face-to-face pricing/no-online-offer rule (`OPEN BUSINESS DECISION` D-02/OD-01).

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED
    SUBMITTED --> UNDER_REVIEW
    SUBMITTED --> CONTACT_PENDING
    SUBMITTED --> REJECTED
    SUBMITTED --> CUSTOMER_CANCELLED
    UNDER_REVIEW --> CONTACT_PENDING
    UNDER_REVIEW --> CONTACTED
    UNDER_REVIEW --> REJECTED
    UNDER_REVIEW --> CUSTOMER_CANCELLED
    CONTACT_PENDING --> CONTACTED
    CONTACT_PENDING --> CUSTOMER_UNAVAILABLE
    CONTACT_PENDING --> REJECTED
    CONTACT_PENDING --> CUSTOMER_CANCELLED
    CONTACTED --> VISIT_SCHEDULED
    CONTACTED --> CUSTOMER_UNAVAILABLE
    CONTACTED --> REJECTED
    CONTACTED --> CUSTOMER_CANCELLED
    VISIT_SCHEDULED --> INSPECTION_IN_PROGRESS
    VISIT_SCHEDULED --> CUSTOMER_UNAVAILABLE
    VISIT_SCHEDULED --> REJECTED
    VISIT_SCHEDULED --> CUSTOMER_CANCELLED
    INSPECTION_IN_PROGRESS --> INSPECTION_COMPLETED
    INSPECTION_IN_PROGRESS --> INSPECTION_FAILED
    INSPECTION_IN_PROGRESS --> CUSTOMER_CANCELLED
    INSPECTION_COMPLETED --> OFFER_MADE
    INSPECTION_COMPLETED --> REJECTED
    INSPECTION_COMPLETED --> CUSTOMER_CANCELLED
    OFFER_MADE --> CUSTOMER_ACCEPTED
    OFFER_MADE --> OFFER_DECLINED
    OFFER_MADE --> CUSTOMER_CANCELLED
    CUSTOMER_ACCEPTED --> DEVICE_COLLECTED
    DEVICE_COLLECTED --> PAYMENT_PENDING
    PAYMENT_PENDING --> PAYMENT_COMPLETED
    PAYMENT_PENDING --> PAYMENT_FAILED
    PAYMENT_FAILED --> PAYMENT_PENDING
    PAYMENT_FAILED --> CUSTOMER_UNAVAILABLE
    PAYMENT_COMPLETED --> COMPLETED
    COMPLETED --> [*]
    REJECTED --> [*]
    CUSTOMER_CANCELLED --> [*]
    CUSTOMER_UNAVAILABLE --> [*]
    OFFER_DECLINED --> [*]
    INSPECTION_FAILED --> [*]

    note right of VISIT_RESCHEDULED
      VISIT_RESCHEDULED exists in AcquisitionStatus map
      with outgoing transitions to VISIT_SCHEDULED,
      CUSTOMER_CANCELLED, CUSTOMER_UNAVAILABLE; no
      incoming transition edge is defined in TRANSITIONS.
      Reschedule endpoints keep status VISIT_SCHEDULED.
    end note
    VISIT_SCHEDULED --> VISIT_RESCHEDULED : no transition edge defined
```

Notes (verified in `AcquisitionStatus`/`SellingRequestService`):

- Customer cancellation via `POST /api/v1/selling-requests/{id}/cancel` is allowed only in pre-collection states per `canCustomerCancel` (SUBMITTED through OFFER_MADE where allowed); cross-customer returns not-found.
- Generic admin `POST /{id}/status` is restricted to `GENERIC_ADMIN_TARGETS` (`UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `CUSTOMER_UNAVAILABLE`, `REJECTED`, `CUSTOMER_CANCELLED`, `INSPECTION_FAILED`, `COMPLETED`) and still validates the allowed transition map; dedicated endpoints handle scheduling, inspection start/complete, offer, collection, payment initiate/record. Generic target `COMPLETED` is only reachable from `PAYMENT_COMPLETED` and also calls inventory intake.
- `VISIT_RESCHEDULED` is defined as a status with outgoing transitions, but no incoming transition is listed in `TRANSITIONS`; reschedule endpoints keep status `VISIT_SCHEDULED` and write history/audit notifications.
- Current `makeOffer` requires `INSPECTION_COMPLETED` (or revises an existing `OFFER_MADE`), sets/revises offer and moves to `OFFER_MADE`. Buyer `offer/accept` requires `OFFER_MADE` and moves to `CUSTOMER_ACCEPTED` or `OFFER_DECLINED`.
- On payment record outcome COMPLETED, operations calls payment `POST /internal/v1/selling-payments` and transitions `PAYMENT_COMPLETED`; on FAILED transitions `PAYMENT_FAILED`.
- On transition to `COMPLETED`, operations calls inventory `POST /internal/v1/inventory/acquired-devices` synchronously inside the transaction; failure rolls back. Inventory intake is idempotent by unique `selling_request_id`.
- DB does not enforce immutability of completed selling requests or their history/messages/attachments/audit logs (`OPEN BUSINESS DECISION` OD-01/OD-13). Append-only trigger exists only for `identity_audit_logs`.

### 2.2 Inventory Unit Lifecycle (`InventoryStatus`, M04) — `IMPLEMENTED`

```mermaid
stateDiagram-v2
    [*] --> INTAKE_PENDING
    INTAKE_PENDING --> REFURBISHMENT_REQUIRED
    INTAKE_PENDING --> QUALITY_APPROVAL
    INTAKE_PENDING --> SCRAPPED
    REFURBISHMENT_REQUIRED --> REFURB_IN_PROGRESS
    REFURBISHMENT_REQUIRED --> SCRAPPED
    REFURB_IN_PROGRESS --> QUALITY_APPROVAL
    REFURB_IN_PROGRESS --> SCRAPPED
    QUALITY_APPROVAL --> AVAILABLE
    QUALITY_APPROVAL --> REFURBISHMENT_REQUIRED
    QUALITY_APPROVAL --> SCRAPPED
    AVAILABLE --> SCRAPPED
    SCRAPPED --> [*]
```

Approval gating (verified in `InventoryService`):

- Quality status must be `PASSED` (aggregate of recorded quality checks; any FAIL yields `FAILED`).
- Refurbishment status must be `COMPLETED` or `NOT_REQUIRED`.
- Device must resolve to an existing active catalog product (`catalog_product_id` or unique SKU via catalog internal API) with product type not `USED`; catalog product type is already constrained to NEW/REFURBISHED.
- Device condition grade `SCRAP` / failed quality blocks availability.
- Approval sets `AVAILABLE` and no longer adjusts catalog stock; catalog stock authority and its internal adjustment endpoint were removed. Scrap is rejected for `RESERVED`/`SOLD` devices; move updates warehouse and writes movement history. Availability is derived by M04 from serialized/quantity state (OD-08 approved direction; runtime `NOT VERIFIED`).
- Inspection, quality check, refurbishment start/complete, approve, scrap, move are admin endpoints; intake creates `CUSTOMER_ACQUISITION` device in `INTAKE_PENDING` and supplier receipt creates `SUPPLIER_STOCK` devices in `INTAKE_PENDING`.

### 2.3 Order Status Lifecycle (M06) — `IMPLEMENTED`

- Created by checkout via internal `POST /internal/v1/orders` as `PENDING_PAYMENT`.
- Payment confirmation internal `POST /internal/v1/orders/{id}/payment-confirmed` transitions `PENDING_PAYMENT -> CONFIRMED`, commits the M04 reservation, and sends `ORDER_CONFIRMED` notification; idempotent if already `CONFIRMED`/`PACKED`/`SHIPPED`/`DELIVERED`.
- Buyer cancel allowed in `PENDING_PAYMENT` or `CONFIRMED`; admin status transitions: `PENDING_PAYMENT -> CANCELLED`, `CONFIRMED -> PACKED | CANCELLED`, `PACKED -> SHIPPED`, `SHIPPED -> DELIVERED`; target set `{CONFIRMED, PACKED, SHIPPED, DELIVERED, CANCELLED}`. Cancellation releases the M04 reservation (active hold or committed sale) instead of restoring a catalog counter.
- Paid-order cancellation does not call the payment service or create an automatic refund; payment remains `SUCCESS` unless an admin/internal refund is recorded. Automatic refund policy remains `OPEN BUSINESS DECISION` (OD-07).

### 2.4 Purchase & Selling Payment Models (M07) — `PARTIALLY IMPLEMENTED`

- Purchase payment create (`BUYER`): validates order via internal lookup, requires order status `PENDING_PAYMENT`, rejects a duplicate active payment, stores the payment with its `Idempotency-Key`, then handles the method flow. COD inserts `PENDING_COD` and calls order payment-confirmed; online methods insert `PROCESSING`, call Razorpay `createOrder`, then the buyer calls `POST /payments/{id}/verify` with Razorpay checkout signature; verified payments move to `PAID_PENDING_CONFIRMATION`, call order payment-confirmed, then become `SUCCESS`. Failures mark the row `FAILED` with a reason and keep the key (V4).
- Payment idempotency: shared `IdempotencyFilter` handles `Idempotency-Key` (max 120 chars; oversized returns 400), caches 2xx-4xx responses per key/path/user, and does not cache 5xx so retries reach the handler. A non-`FAILED` purchase payment with the same user+key replays; a `FAILED` payment allows a new row with the same key; key reuse for a different order returns `409 IDEMPOTENCY_KEY_REUSED`. Refunds use `payment_refunds.idempotency_key` unique per payment.
- Webhooks and audit: `POST /api/v1/webhooks/payments/razorpay` verifies `X-Razorpay-Signature` HMAC, de-duplicates by `(provider, event_id)` in `payment_webhook_events`, and processes payment/refund events; `payment_audit_logs` is immutable by trigger.
- Admin/internal APIs: admin list/refund/refund-status/audit/reconciliation endpoints require any of `PAYMENT_READ`, `PAYMENT_REFUND`, `PAYMENT_RECONCILE`, `PAYOUT_EXECUTE`; internal `POST /internal/v1/payments/refunds` creates a refund for a payment/order.
- Selling payment record internal: outcome `COMPLETED` or `FAILED`, method `BANK_TRANSFER`/`UPI`/`CASH`/`CHEQUE`, inserts `RC-SPAY...` reference and admin-entered/provider reference (or `SIM-...` when absent). Direct payment recording, not bank/UPI payout; no selling-payment idempotency key (`OD-07`).
- Status values DB checks: purchase `PROCESSING/PAID_PENDING_CONFIRMATION/SUCCESS/FAILED/PENDING_COD/PARTIALLY_REFUNDED/REFUNDED`; refund `PROCESSING/COMPLETED/FAILED`; selling `COMPLETED/FAILED`.

---

## 3. Synchronous Internal Integrations

All internal calls are HTTP JSON via Spring `RestClient` with `X-Internal-Token`; base URLs configurable via `REVOCART_*_URL` environment variables. No load-balanced client-side discovery for internal clients (direct base URLs). No timeout/retry/circuit-breaker configuration on these clients.

| Caller | Target internal endpoint | Purpose |
|---|---|---|
| M05 Pricing/Checkout | Catalog `GET /internal/v1/catalog/products/{id}` | Validate cart product/price/status |
| M05 Pricing/Checkout | Inventory `GET /internal/v1/inventory/availability/{id}`, `POST /internal/v1/inventory/reservations`, `POST /internal/v1/inventory/reservations/{ref}/release` | Validate authoritative availability, create checkout reservation, release on order-create failure |
| M05 Pricing/Checkout | Orders `POST /internal/v1/orders` | Create order from cart with reservation reference |
| M06 Orders | Inventory `POST /internal/v1/inventory/reservations/{ref}/commit`, `.../release` | Commit on payment confirmation; release on buyer/admin cancellation |
| M06 Orders | Support/Notification `POST /internal/v1/notifications` | Order confirmation/cancellation notifications |
| M07 Payments | Orders `GET /internal/v1/orders/{id}`; `POST /internal/v1/orders/{id}/payment-confirmed` | Validate payable order/ownership and confirm payment |
| M08 Operations | Inventory `POST /internal/v1/inventory/acquired-devices` | Create inventory device when selling request reaches `COMPLETED` (sync inside transaction; failure rolls back) |
| M08 Operations | Payments `POST /internal/v1/selling-payments`; `GET /internal/v1/selling-payments` | Record query selling payout outcome |
| M08 Operations | Support/Notification `POST /internal/v1/notifications` | Notify customer at submission/status/messages/visit/inspection/offer/collection/payment milestones |
| M04 Inventory | Catalog `GET /internal/v1/catalog/products/{id}` | Validate catalog link on intake/approval (no stock adjustment) |
| M10 Reporting | All domain `GET /internal/v1/*/stats` (identity, catalog, inventory, order, payment, operations/selling-requests, support, notifications) | Aggregate admin analytics sections; downstream errors degrade section to `available=false` with error detail. Prior audit recorded startup failure because the `RestClient.Builder` bean was missing; Phase C added an explicit builder bean. Runtime is `NOT VERIFIED`. |

### 3.1 Failure & Consistency Behavior

- Internal token validation: constant-time check in controllers; prior audit exception: identity stats returns 500 for missing/wrong token.
- Operations completion -> inventory intake is synchronous inside transaction: if inventory intake fails, completion rolls back (no completed acquisition without inventory device). Idempotency by unique `selling_request_id` handles retries after ambiguous response; if duplicate with mismatched payload, inventory rejects conflict. Payment notification calls during completion are not transactional/idempotent with the same guarantee (no idempotency keys for notifications or selling-payment recording; purchase-payment/refund idempotency is implemented in M07; `OPEN BUSINESS DECISION` OD-13 / D-06).
- Purchase payment create marks the payment `FAILED` if COD order confirmation or gateway order creation fails after the payment insert. Online verification sets `PAID_PENDING_CONFIRMATION`; if order confirmation fails there, the payment stays `PAID_PENDING_CONFIRMATION` with an `ORDER_CONFIRMATION_PENDING` audit so verification can be retried. A retry after `FAILED` with the same `Idempotency-Key` creates a new row and keeps the failed row (V4). Checkout creates an M04 reservation before order creation and releases it if order creation fails; payment confirmation commits the reservation and a failed commit rolls back the order confirmation. A late payment after expiry returns `409` (no re-reservation rule is invented).
- Reporting catches client errors/resource access errors per section; overview aggregates available sections. The missing `RestClient.Builder` wiring defect is repaired at source level (explicit bean); runtime is `NOT VERIFIED` and resilience/architecture decisions remain OD-12/OD-13.
- M07 `OrderInternalClient` and `RazorpayClient` use configured connect/read timeouts; no retry loop or circuit breaker is configured. Several internal calls execute inside `@Transactional` methods (dual-write/consistency and thread-blocking risk). Prior audit evidence in `docs/audit/INTER_SERVICE_COMMUNICATION.md`.

### 3.2 Database & Messaging Diagram

```mermaid
flowchart LR
  subgraph Services["Business services (Spring Boot)"]
    M01[M01 Identity :8081]
    M03[M03 Catalog & Search :8083]
    M04[M04 Inventory & Refurb :8084]
    M05[M05 Pricing/Checkout :8085]
    M06[M06 Orders :8086]
    M07[M07 Payments :8087]
    M08[M08 Operations :8088]
    M09[M09 Support/Notifications :8089]
    M10[M10 Reporting :8090]
  end

  subgraph DBs["PostgreSQL databases (:5433 local)"]
    DB01[(revocart_identity<br/>18 tables)]
    DB03[(revocart_catalog_search<br/>7 tables)]
    DB04[(revocart_inventory_refurb<br/>12 tables)]
    DB05[(revocart_pricing_checkout<br/>10 tables)]
    DB06[(revocart_order_fulfillment<br/>13 tables)]
    DB07[(revocart_payments<br/>5 tables)]
    DB08[(revocart_operations<br/>27 tables)]
    DB09[(revocart_support_notification<br/>20 tables)]
    DB10[(revocart_reporting<br/>1 table)]
  end

  M01 --- DB01
  M03 --- DB03
  M04 --- DB04
  M05 --- DB05
  M06 --- DB06
  M07 --- DB07
  M08 --- DB08
  M09 --- DB09
  M10 -. Flyway baseline only .- DB10

  M05 -->|REST /internal/v1| M03
  M05 -->|REST /internal/v1| M06
  M07 -->|REST /internal/v1| M06
  M07 -->|REST /internal/v1| M03
  M08 -->|REST /internal/v1| M04
  M08 -->|REST /internal/v1| M07
  M08 -->|REST /internal/v1| M09
  M06 -->|REST /internal/v1| M03
  M06 -->|REST /internal/v1| M09
  M04 -->|REST /internal/v1| M03
  M10 -. REST /internal/v1 stats (prior audit startup failure, source fix applied) .-> M01
  M10 -.-> M03
  M10 -.-> M04
  M10 -.-> M06
  M10 -.-> M07
  M10 -.-> M08
  M10 -.-> M09

  M01 <-->|outbox relay / consumer / DLT| KAFKA[(Kafka :9092)]
  M01 ---|auth rate limit Redis + local fallback| REDIS[(Redis :6379)]
  GW[Gateway :8080] ---|rate limit Redis + local fallback| REDIS
  M03 -. unused ES client/health .-> ES[(Elasticsearch :9200)]
  M08 -. local filesystem uploads; MinIO config only .-> FS[[REVOCART_UPLOAD_DIR]]

  classDef planned stroke-dasharray: 5 5;
  class KAFKA,ES,FS planned;
```

### 3.3 Kafka / Outbox Status (`PARTIALLY IMPLEMENTED`)

- M01 Identity implements transactional outbox (`outbox_events`, V6 retry columns), `processed_events`, `outbox_replay_audit`; relay scheduler with claiming/retry/backoff/jitter/max attempts; admin failed-event inspection/replay endpoints guarded by identity permissions; Kafka consumer with idempotency/DLT (`StaffOffboardedConsumer`, DLT topic configurable). Protected docs: `docs/development/KAFKA-OUTBOX-RETRY.md`, `KAFKA-OUTBOX-RECOVERY.md`, `KAFKA-CONSUMER-RELIABILITY.md` (unchanged).
- Other 8 services include Kafka starter/configuration (`bootstrap-servers`, consumer group) but no business producers/consumers/outbox tables. Commerce/acquisition workflows rely on synchronous REST calls. Broad Kafka event choreography is `PLANNED` / `OPEN BUSINESS DECISION` (OD-12).
- Identity `StaffOffboardedConsumer` comments refer to M08 workforce events; no producer for those events exists in current repo (workforce module is not implemented) — `CONFIGURED ONLY`/consumer path remains for future events.
- Gateway `application.yml` and identity YAML configure Kafka/Redis; no broker startup requirement is enforced in code beyond connectivity for outbox relay/consumer when enabled.

---

## 4. Transactions & Consistency Constraints

- Each service uses local PostgreSQL transactions via `JdbcTemplate`/repositories; no distributed transaction/XA.
- Operations completion -> inventory intake: remote call inside local transaction gives rollback on failure but holds DB transaction open during HTTP I/O; remote success followed by local commit failure is possible (no formal compensation; retry idempotent for inventory).
- Checkout: obtains M04 authoritative availability, creates a reservation with configurable expiry, creates the order with the reservation reference, and releases the reservation on order-create failure. M04 row locking prevents concurrent oversell. Payment confirmation commits; cancellation releases; abandoned checkouts expire. Exact TTL/payment-failure policy is pending/ configurable (OD-08 resolved direction; runtime `NOT VERIFIED`; remote calls remain in local transactions, OD-13).
- Payments: local insert then remote order confirmation; marks FAILED on failure; payment create accepts `Idempotency-Key` (max 120), non-`FAILED` payments replay, and a retry after `FAILED` creates a new row with the same key (V4); the shared filter caches 2xx-4xx responses and does not cache 5xx responses; no outbox; paid-order cancellation does not automatically refund (OD-07).
- Reporting: read-only aggregation, no data duplication; section degradation only after startup works.
- No cross-service foreign keys or shared database connections.

---

## 5. Deviations, Conflicts & Open Business Decisions

| ID | Decision conflict / gap | Required decision |
|---|---|---|
| D-06 | Acquisition completion uses synchronous REST with transaction rollback; no compensation/outbox | Decide retry/outbox/compensation and remote call transaction boundary (OD-13). |
| OD-07 | Payment gateway, COD, refunds, webhooks and immutable audit schema/flows exist; selling payout is still direct-recorded | Production Razorpay credentials/flow, COD eligibility/limits, automatic refund on paid cancellation, reconciliation policy, webhook/refund idempotency contract. |
| OD-08 | **Direction approved and source-implemented; runtime `NOT VERIFIED`.** M04 is the single stock authority; catalog stock removed; both serialized/quantity models, store mapping, reservations/expiry, transfers and low-stock queries exist. | Remaining configurable/pending: business TTL, payment-failure/late-payment rules, checkout store routing/serviceability, transfer approvals, low-stock notification channels (`01` §7.1). |
| OD-09 | Supplier master/POs/payments/reconciliation absent | Minimum offline supplier data/approval process (no supplier portal). |
| OD-12 | Kafka domain events only identity; Config Server absent; Elasticsearch unused; reporting live aggregation/startup | Event scope/topics/schemas/outbox rollout; Config Server backend; ES disposition; reporting architecture and startup fix. |
| OD-13 | Audit immutability partial; async/outbox compensation/integration idempotency | Define immutable completion/audit guarantees, idempotency keys and testing strategy. |
| D-02 / OD-01 | Online offer states/endpoints conflict with approved face-to-face pricing/no online offer | Decide removal/disable/exception and migration of existing offer data. |
| D-01 / OD-02 | Attachment schema allows `DOCUMENT`/PDF and local FS storage conflicts with product-photos-only/private S3 | Decide schema/content restrictions, S3 migration, retention/scanning. |
| D-03 / OD-03 | Buyer notification inbox/read-unread implemented despite approved exclusion | Decide remove/deprecate endpoints/columns or approve exception. |
