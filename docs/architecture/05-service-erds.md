# 05 - Service Entity-Relationship Diagrams (Implemented Schema Baseline)

**Document Status (verified against repository migrations 2026-12-17, including M07 V3/V4):** `IMPLEMENTED` schema baseline exactly as defined by **46 Flyway migrations** across 9 PostgreSQL databases (`docker/postgres/init-databases.sql`). **113 tables** exist across the 9 service databases; M10 reporting owns `report_snapshots` (1 table, V2). No cross-service foreign keys, no shared tables, no cross-database joins.

**Execution status:** Static review of migration SQL only; **`NOT VERIFIED`** at runtime (no migrations were applied, no builds/tests/services were run in this documentation pass).

**Reading notes:**
- Column types are simplified (`VARCHAR`, `NUMERIC`, `INT`, `BIGINT`, `TIMESTAMPTZ`, `UUID`, `BOOLEAN`, `JSONB`, `TEXT`, `DATE`, `TIME`) for Mermaid readability; lengths/defaults/CHECK constraints/indexes are summarized in each section and in `03-data-events-and-distributed-workflows.md`.
- Only relationships backed by database foreign keys are drawn. References to other services or unconstrained UUID columns are **logical references** (noted per section) and are intentionally not drawn as FK edges across databases.
- Expandable/planned features not present in current migrations remain `PLANNED` and listed in `docs/traceability/REQUIREMENTS_TRACEABILITY.md` and `01-architecture-overview-and-service-reconciliation.md` (remaining OD items). They are not invented here.

---

## Table Inventory (46 migrations / 113 tables)

| Database | Service | Migrations | Table count | Table names |
|---|---|---|---:|---|
| `revocart_identity` | M01 | V1–V12 (12) | 16 | `group_permissions`, `identity_audit_logs`, `otp_challenges`, `outbox_events`, `outbox_replay_audit`, `password_history`, `permission_groups`, `permissions`, `processed_events`, `refresh_sessions`, `role_permissions`, `roles`, `user_accounts`, `user_permission_groups`, `user_permissions`, `user_roles` |
| `revocart_catalog_search` | M03 | V1–V5 (5) | 7 | `catalog_products`, `product_attribute_values`, `product_attributes`, `product_media`, `product_variants`, `recommendation_rules`, `wishlist_items` |
| `revocart_inventory_refurb` | M04 | V1–V4 (4) | 12 | `warehouses`, `supplier_stock_receipts`, `inventory_devices`, `inventory_quality_checks`, `inventory_refurbishment_tasks`, `inventory_movements`, `inventory_product_configs`, `inventory_stock_items`, `inventory_stock_movements`, `inventory_stock_transfers`, `inventory_reservations`, `inventory_reservation_items` |
| `revocart_pricing_checkout` | M05 | V1–V3 (3) | 10 | `cart_items`, `carts`, `checkout_idempotency`, `coupon_redemptions`, `coupons`, `gst_registration`, `promotion_rules`, `shipping_rates`, `shipping_zones`, `tax_configurations` |
| `revocart_order_fulfillment` | M06 | V1–V6 (6) | 13 | `gst_credit_notes`, `gst_debit_notes`, `gst_invoice_items`, `gst_invoices`, `order_cancellation_items`, `order_cancellations`, `order_idempotency`, `order_items`, `order_shipment_items`, `order_shipments`, `order_status_history`, `orders`, `outbox_events` |
| `revocart_payments` | M07 | V1–V4 (4) | 5 | `purchase_payments`, `selling_payments`, `payment_refunds`, `payment_webhook_events`, `payment_audit_logs` |
| `revocart_operations` | M08 | V1–V6 (6) | 27 | `acquisition_corrections`, `acquisition_inspections`, `appointment_history`, `appointments`, `banners`, `campaigns`, `courier_providers`, `courier_service_regions`, `courier_tracking_events`, `homepage_section_items`, `homepage_sections`, `inspection_checklist_items`, `inspection_checklists`, `media_assets`, `outbox_events`, `purchase_order_items`, `purchase_order_receipt_items`, `purchase_order_receipts`, `purchase_orders`, `selling_request_attachments`, `selling_request_audit_logs`, `selling_request_messages`, `selling_request_status_history`, `selling_requests`, `stores`, `supplier_payments`, `suppliers` |
| `revocart_support_notification` | M09 | V1–V5 (5) | 20 | `notification_admin_recipients`, `notification_deliveries`, `notification_preferences`, `notification_template_audit`, `notification_template_versions`, `notification_templates`, `notifications`, `processed_events`, `return_inspections`, `return_items`, `return_policies`, `return_refunds`, `returns`, `support_ticket_messages`, `support_tickets`, `warranty_appointments`, `warranty_claim_events`, `warranty_claims`, `warranty_entitlements`, `warranty_policies` |
| `revocart_reporting` | M10 | V1–V2 (2) | 1 | `report_snapshots` |

`V1__initial_schema.sql` in M03–M10 contains only `SELECT 1;` (baseline, no tables); actual tables start in V2. Identity V1–V12 add schema/data. Migrations are append-only and must not be edited; `V8__consolidate_public_roles.sql` removes legacy `PARTNER` role assignments/role and constrains roles to `ADMIN`/`BUYER`; V9–V12 add permission groups/overrides, password lockout/history and admin permission seeding, and remove MFA tables/columns (`V12__remove_mfa.sql`).

---

## 1. M01 Identity — `revocart_identity`

**Migrations:** V1 core identity, V2 sessions/OTP/audit/outbox, V3 legacy role/permission seeds, V4 append-only trigger on `identity_audit_logs`, V5 identity role-permission mappings, V6 outbox retry columns, V7 outbox replay audit + outbox permissions, V8 consolidate public roles.

```mermaid
erDiagram
    user_accounts ||--o{ user_roles : "assigned"
    roles ||--o{ user_roles : "granted"
    roles ||--o{ role_permissions : "maps"
    permissions ||--o{ role_permissions : "mapped"
    user_accounts ||--o{ user_permissions : "direct"
    permissions ||--o{ user_permissions : "granted"
    user_accounts ||--o{ refresh_sessions : "owns"
    user_accounts ||--o{ otp_challenges : "challenged"
    outbox_events ||--o{ outbox_replay_audit : "replayed"

    user_accounts {
        UUID id PK
        VARCHAR email UK "nullable; unique when present"
        VARCHAR phone UK "nullable; unique when present"
        VARCHAR password_hash
        VARCHAR full_name
        VARCHAR account_status "PENDING_VERIFICATION|ACTIVE|SUSPENDED|DEACTIVATED"
        BOOLEAN is_internal_staff
        INT token_version
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    roles {
        UUID id PK
        VARCHAR code UK "ADMIN|BUYER after V8"
        VARCHAR description
    }
    user_roles {
        UUID user_id PK, FK
        UUID role_id PK, FK
        UUID assigned_by
        TIMESTAMPTZ assigned_at
    }
    permissions {
        UUID id PK
        VARCHAR code UK
        VARCHAR module_scope
        VARCHAR description
    }
    role_permissions {
        UUID role_id PK, FK
        UUID permission_id PK, FK
    }
    user_permissions {
        UUID id PK
        UUID user_id FK
        UUID permission_id FK
        UUID location_scope "nullable; optional location scope"
        UUID assigned_by
        TIMESTAMPTZ assigned_at
    }
    refresh_sessions {
        UUID id PK
        UUID user_id FK
        VARCHAR token_hash UK
        UUID family_id
        BOOLEAN revoked
        VARCHAR device_info
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ revoked_at
    }
    otp_challenges {
        UUID id PK
        UUID user_id FK "nullable"
        VARCHAR target
        VARCHAR channel "EMAIL|SMS"
        VARCHAR purpose "REGISTRATION|LOGIN|PASSWORD_RESET"
        VARCHAR otp_hash
        INT attempts
        BOOLEAN verified
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ created_at
    }
    identity_audit_logs {
        UUID id PK
        UUID actor_id "logical user reference"
        UUID target_user_id "logical user reference"
        VARCHAR action
        JSONB metadata
        VARCHAR correlation_id
        TIMESTAMPTZ created_at
    }
    outbox_events {
        UUID id PK
        VARCHAR aggregate_id
        VARCHAR event_type
        VARCHAR topic
        TEXT payload
        VARCHAR status "PENDING|PUBLISHED|FAILED"
        INT retry_count
        TIMESTAMPTZ created_at
        TIMESTAMPTZ published_at
        TIMESTAMPTZ next_retry_at "added V6"
        TEXT last_error "added V6"
        TIMESTAMPTZ failed_at "added V6"
    }
    processed_events {
        UUID event_id PK
        VARCHAR consumer_group PK
        TIMESTAMPTZ processed_at
    }
    outbox_replay_audit {
        UUID id PK
        UUID outbox_event_id FK
        UUID actor_id
        TIMESTAMPTZ replayed_at
        VARCHAR previous_status
        VARCHAR new_status
        VARCHAR outcome
        TEXT reason
        VARCHAR correlation_id
    }
```

**Notes:**
- `user_accounts`: CHECK contact present (`email` or `phone`); email/phone unique nullable. No Super Admin flag (`PLANNED`, OD-04). MFA columns were removed by `V12__remove_mfa.sql`; lockout and password-history columns exist from `V10`.
- `roles`: V1 CHECK allowed `ADMIN/BUYER/PARTNER`; V8 migrates `PARTNER` assignments to `BUYER` and replaces CHECK with `code IN ('ADMIN','BUYER')`. V3 legacy seed rows for retired-module permissions remain in `permissions` (append-only history).
- `user_permissions`: partial unique indexes `(user_id, permission_id)` where `location_scope IS NULL` and `(user_id, permission_id, location_scope)` where not null; flat permission codes only, no permission-group table or Redis cache (`PLANNED`, OD-05).
- `identity_audit_logs` is append-only enforced by trigger `trg_identity_audit_logs_append_only` (V4) rejecting UPDATE/DELETE. Other services' audit/history tables lack such triggers.
- `otp_challenges` purpose includes `PASSWORD_RESET` but no reset endpoint exists.
- `outbox_events` has indexes on `(status, created_at)`, `(status, next_retry_at, created_at)`, `(status, failed_at, created_at)`. `processed_events` composite PK `(event_id, consumer_group)`.
- `processed_events` has no FK to outbox events (idempotency ledger for consumers).
- Identity owns the only transactional outbox/relay/consumer/DLT implementation (`IMPLEMENTED` identity-scope only; broader Kafka events `PLANNED`, OD-12).

---

## 2. M03 Catalog — `revocart_catalog_search`

**Migrations:** V1 baseline (`SELECT 1`), V2 `catalog_products` + 8 seed products, V3 drops `stock_quantity`, V4 `wishlist_items` (CAT-07).

```mermaid
erDiagram
    catalog_products ||--o{ wishlist_items : "saved"
    wishlist_items {
        UUID id PK
        UUID user_id "logical M01 buyer reference"
        UUID product_id FK
        TIMESTAMPTZ created_at
    }
    catalog_products {
        UUID id PK
        VARCHAR sku UK
        VARCHAR name
        VARCHAR brand
        VARCHAR category
        TEXT description
        VARCHAR product_type "NEW|REFURBISHED"
        NUMERIC price ">= 0"
        VARCHAR currency "default INR"
        TEXT image_url "nullable; single image URL"
        TEXT specs "nullable; free text key:value pipe list"
        VARCHAR status "ACTIVE|INACTIVE"
        BOOLEAN featured
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
```

**Notes:**
- No category, brand, product-variant, attribute, media, review, rating, coupon, or recommendation tables exist (`PLANNED`, OD-11). Category/brand are string columns; public facets are derived by grouping.
- `wishlist_items` stores a buyer's saved product links: unique `(user_id, product_id)`, FK to `catalog_products(id) ON DELETE CASCADE`, indexes on `(user_id, created_at DESC)` and `(product_id)`. It stores no stock or availability.
- Catalog owns product master data only. `stock_quantity` was dropped in V3; M04 is the single stock authority (OD-08 approved direction, runtime `NOT VERIFIED`).
- Indexes: `(status, product_type)`, `(category)`, `(brand)`.
- No cross-service FK: `catalog_products.id` is referenced logically by M04 `inventory_devices.catalog_product_id`, M05 `cart_items.product_id`, and M06 `order_items.product_id`.
- Seed rows: 8 products (`30000000-0000-0000-0000-000000000001`..`...0008`) in `Smartphones`, `Laptops`, `Tablets`, `Audio`, `Smartwatches`; `NEW`/`REFURBISHED` only.

---

## 3. M04 Inventory — `revocart_inventory_refurb`

**Migrations:** V1 baseline (`SELECT 1`), V2 `inventory_management.sql` (6 tables + default `MAIN-WH` warehouse seed), V3 `inventory_authority_and_reservations.sql` (6 tables, location/device columns, baseline quantity stock).

```mermaid
erDiagram
    warehouses ||--o{ supplier_stock_receipts : "receives"
    warehouses ||--o{ inventory_devices : "stores"
    supplier_stock_receipts ||--o{ inventory_devices : "sources"
    inventory_devices ||--o{ inventory_quality_checks : "checked"
    inventory_devices ||--o{ inventory_refurbishment_tasks : "refurbished"
    inventory_devices ||--o{ inventory_movements : "history"
    warehouses ||--o{ inventory_movements : "from_warehouse"
    warehouses ||--o{ inventory_movements : "to_warehouse"
    warehouses ||--o{ inventory_stock_items : "holds"
    warehouses ||--o{ inventory_stock_transfers : "from_location"
    warehouses ||--o{ inventory_stock_transfers : "to_location"
    inventory_stock_items ||--o{ inventory_stock_movements : "stock_history"
    inventory_stock_items ||--o{ inventory_reservation_items : "quantity_target"
    inventory_devices ||--o{ inventory_reservation_items : "serialized_target"
    inventory_reservations ||--o{ inventory_reservation_items : "contains"

    warehouses {
        UUID id PK
        VARCHAR code UK
        VARCHAR name
        TEXT address
        BOOLEAN active
        VARCHAR location_type "WAREHOUSE|STORE"
        UUID store_id "logical M08 store reference; unique when present"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    supplier_stock_receipts {
        UUID id PK
        VARCHAR receipt_reference UK
        VARCHAR supplier_name "free-text; no supplier master table"
        VARCHAR supplier_invoice_reference "nullable"
        UUID warehouse_id FK
        UUID received_by "logical user reference"
        TEXT notes
        INT total_units "> 0"
        TIMESTAMPTZ created_at
    }
    inventory_devices {
        UUID id PK
        VARCHAR unit_code UK
        VARCHAR source_type "SUPPLIER_STOCK|CUSTOMER_ACQUISITION"
        UUID supplier_receipt_id FK "nullable; required for supplier source"
        UUID selling_request_id UK "nullable; unique; required for acquisition source"
        VARCHAR selling_request_reference
        UUID customer_id "logical customer reference"
        VARCHAR customer_name
        VARCHAR customer_phone
        VARCHAR customer_city
        VARCHAR customer_state
        UUID catalog_product_id "logical catalog reference"
        VARCHAR sku
        VARCHAR device_category
        VARCHAR brand
        VARCHAR model
        VARCHAR variant
        VARCHAR storage
        INT purchase_year
        VARCHAR imei "unique case-insensitive when present"
        VARCHAR serial_number "unique case-insensitive when present"
        NUMERIC acquisition_cost ">= 0"
        VARCHAR currency "default INR"
        VARCHAR condition_grade "NEW|USED|GRADE_A|GRADE_B|GRADE_C|SCRAP"
        VARCHAR inspection_result
        TEXT inspection_findings
        JSONB inspection_tests
        JSONB condition_checklist "default {}"
        VARCHAR quality_status "PENDING|PASSED|FAILED"
        VARCHAR refurbishment_status "NOT_REQUIRED|REQUIRED|IN_PROGRESS|COMPLETED"
        VARCHAR status "INTAKE_PENDING|REFURBISHMENT_REQUIRED|REFURB_IN_PROGRESS|QUALITY_APPROVAL|AVAILABLE|RESERVED|SOLD|SCRAPPED"
        UUID reserved_by_reservation_id "nullable; set while RESERVED/after SOLD"
        TIMESTAMPTZ reserved_at
        UUID warehouse_id FK
        TEXT notes
        UUID created_by
        UUID updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        INT version "optimistic lock"
    }
    inventory_quality_checks {
        UUID id PK
        UUID device_id FK
        VARCHAR check_type
        VARCHAR result "PASS|FAIL"
        TEXT notes
        UUID checked_by
        TIMESTAMPTZ checked_at
    }
    inventory_refurbishment_tasks {
        UUID id PK
        UUID device_id FK
        VARCHAR task_type
        VARCHAR status "IN_PROGRESS|COMPLETED|CANCELLED"
        UUID assigned_to
        TEXT notes
        UUID created_by
        TIMESTAMPTZ started_at
        TIMESTAMPTZ completed_at
        UUID completed_by
    }
    inventory_movements {
        UUID id PK
        UUID device_id FK
        VARCHAR movement_type
        VARCHAR from_status
        VARCHAR to_status
        UUID from_warehouse_id FK "nullable"
        UUID to_warehouse_id FK "nullable"
        VARCHAR reference_type
        UUID reference_id
        TEXT details
        UUID actor_id
        VARCHAR actor_role
        TIMESTAMPTZ created_at
    }
    inventory_product_configs {
        UUID catalog_product_id PK "logical M03 reference"
        VARCHAR inventory_model "SERIALIZED|QUANTITY"
        INT low_stock_threshold ">= 0"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    inventory_stock_items {
        UUID id PK
        UUID catalog_product_id "logical M03 reference"
        VARCHAR variant_key "default ''"
        UUID warehouse_id FK
        VARCHAR sku
        INT on_hand_quantity ">= 0"
        INT reserved_quantity ">= 0; <= on_hand"
        INT low_stock_threshold ">= 0"
        NUMERIC last_unit_cost
        VARCHAR currency
        INT version
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    inventory_stock_movements {
        UUID id PK
        UUID stock_item_id FK
        VARCHAR movement_type "RECEIVED|ADJUSTMENT|RESERVED|SALE|RETURNED|TRANSFER_IN|TRANSFER_OUT|OPENING_BALANCE|..."
        INT quantity_delta
        INT reserved_delta
        INT on_hand_after
        INT reserved_after
        NUMERIC unit_cost
        VARCHAR currency
        VARCHAR reference_type
        UUID reference_id
        VARCHAR reason
        UUID actor_id
        VARCHAR actor_role
        TIMESTAMPTZ created_at
    }
    inventory_stock_transfers {
        UUID id PK
        VARCHAR transfer_reference UK
        UUID catalog_product_id
        VARCHAR variant_key
        UUID from_warehouse_id FK
        UUID to_warehouse_id FK
        INT quantity "> 0"
        VARCHAR status "COMPLETED|CANCELLED"
        TEXT note
        UUID actor_id
        TIMESTAMPTZ created_at
    }
    inventory_reservations {
        UUID id PK
        VARCHAR reservation_reference UK
        VARCHAR reference_type "CHECKOUT|ORDER"
        UUID reference_id
        UUID customer_id
        VARCHAR status "ACTIVE|COMMITTED|RELEASED|EXPIRED"
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ committed_at
        TIMESTAMPTZ released_at
        VARCHAR release_reason
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    inventory_reservation_items {
        UUID id PK
        UUID reservation_id FK
        VARCHAR line_type "SERIALIZED|QUANTITY"
        UUID catalog_product_id
        UUID inventory_device_id FK "serialized target"
        UUID stock_item_id FK "quantity target"
        UUID warehouse_id FK
        INT quantity "> 0; 1 for serialized"
        TIMESTAMPTZ created_at
    }
```

**Notes:**
- CHECK constraints: `chk_acquired_reference` requires `selling_request_id` when `source_type = CUSTOMER_ACQUISITION`; `chk_supplier_reference` requires `supplier_receipt_id` when `source_type = SUPPLIER_STOCK`.
- Unique partial indexes `uq_inventory_devices_imei` on `UPPER(imei)` where not null and `uq_inventory_devices_serial` on `UPPER(serial_number)` where not null. `selling_request_id` is UNIQUE, making acquisition intake idempotent.
- Other indexes: status/updated, source/created, catalog/status, warehouse, selling_request.
- M04 V3 adds `inventory_product_configs`, `inventory_stock_items`, `inventory_stock_movements`, `inventory_stock_transfers`, `inventory_reservations` and `inventory_reservation_items`, plus `warehouses.location_type/store_id` and device `RESERVED`/`SOLD` statuses. Reservations are M04-owned and reference M05/M06 logically by opaque reservation reference.
- Supplier master, purchase orders, supplier payments/reconciliation, transfer approvals and stock-alert delivery tables still do not exist (`PLANNED`, OD-08 pending detail/OD-09). Quantity transfers are immediate `COMPLETED` documents; a device move updates `warehouse_id` and appends `inventory_movements`.
- `inventory_devices`/`inventory_stock_items` reference catalog products logically (`catalog_product_id`/`sku`); `warehouses.store_id` references M08 logically. No cross-DB FK. `variant_key` allows variant-level stock/threshold without a catalog variant table (OD-11).
- Stock movement rows record source, reason, actor and reference; device movements remain history by convention, not protected by a DB immutability trigger.

---

## 4. M05 Pricing/Checkout — `revocart_pricing_checkout`

**Migrations:** V1 baseline (`SELECT 1`), V2 `cart_and_checkout.sql` (2 tables only).

```mermaid
erDiagram
    carts ||--o{ cart_items : "contains"
    carts {
        UUID id PK
        UUID customer_id UK "one cart per authenticated JWT subject"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    cart_items {
        UUID id PK
        UUID cart_id FK
        UUID product_id "logical catalog reference"
        VARCHAR sku
        VARCHAR name
        VARCHAR brand
        TEXT image_url
        VARCHAR product_type
        NUMERIC unit_price ">= 0"
        VARCHAR currency "default INR"
        INT quantity "> 0"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
```

**Correction:** Earlier documentation claimed checkout-record/order-snapshot tables in M05. **They do not exist.** Only `carts` and `cart_items` exist; order item snapshots live in M06 `order_items`. Unique constraint `uq_cart_items_product (cart_id, product_id)`. M05 has no coupon, discount, tax, shipping, COD, or checkout-idempotency tables (`PLANNED`, OD-07/OD-10/OD-13), and it owns no reservation table - reservations live in M04 (`inventory_reservations`/`inventory_reservation_items`, OD-08).

---

## 5. M06 Orders — `revocart_order_fulfillment`

**Migrations:** V1 baseline (`SELECT 1`), V2 `orders.sql` (3 tables), V3 `order_inventory_reservations.sql` (adds `orders.reservation_reference` + partial unique index).

```mermaid
erDiagram
    orders ||--o{ order_items : "has"
    orders ||--o{ order_status_history : "tracks"
    orders {
        UUID id PK
        VARCHAR order_number UK
        UUID user_id "logical identity reference"
        VARCHAR status "PENDING_PAYMENT|CONFIRMED|PACKED|SHIPPED|DELIVERED|CANCELLED (service-checked; no CHECK)"
        NUMERIC subtotal ">= 0"
        NUMERIC shipping_fee ">= 0; default 0"
        NUMERIC total ">= 0"
        VARCHAR currency "default INR"
        VARCHAR reservation_reference "nullable; unique when present; opaque M04 reference"
        VARCHAR ship_full_name
        VARCHAR ship_phone
        VARCHAR ship_line1
        VARCHAR ship_line2 "nullable"
        VARCHAR ship_city
        VARCHAR ship_state
        VARCHAR ship_pincode
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    order_items {
        UUID id PK
        UUID order_id FK
        UUID product_id "logical catalog reference; snapshot below"
        VARCHAR sku
        VARCHAR name
        TEXT image_url
        VARCHAR product_type
        NUMERIC unit_price ">= 0"
        INT quantity "> 0"
        NUMERIC line_total ">= 0"
    }
    order_status_history {
        UUID id PK
        UUID order_id FK
        VARCHAR from_status
        VARCHAR to_status
        UUID actor_id
        VARCHAR actor_role
        TEXT note
        TIMESTAMPTZ occurred_at
    }
```

**Notes:**
- `order_items` is the purchase-time product/price snapshot; there is no separate M05 snapshot table.
- M06 V4 adds order shipment/cancellation and GST invoice tables; M07 owns payment refunds (`payment_refunds`). Courier provider integration, delivery/pickup rules, returns/exchange/warranty and reviews remain `PLANNED` (OD-10/OD-07).
- `orders.status` is a free `VARCHAR(30)` constrained only by `OrderService` transitions (`PENDING_PAYMENT -> CONFIRMED -> PACKED -> SHIPPED -> DELIVERED`; `CANCELLED` from `PENDING_PAYMENT`/`CONFIRMED`; service-side only).
- `order_items.product_id`/`order_status_history.actor_id` are logical references; no cross-service FKs.

---

## 6. M07 Payments — `revocart_payments`

**Migrations:** V1 baseline (`SELECT 1`); V2 `payments.sql`; V3 `razorpay_refunds_and_audit.sql`; V4 `payment_idempotency_history.sql` (5 tables).

```mermaid
erDiagram
    purchase_payments {
        UUID id PK
        VARCHAR payment_reference UK "RC-PAY..."
        UUID order_id "logical order reference"
        VARCHAR order_number "logical order reference"
        UUID user_id "logical identity reference"
        NUMERIC amount ">= 0"
        VARCHAR currency "default INR"
        VARCHAR method "UPI|CARD|NETBANKING|WALLET in service"
        VARCHAR status "PROCESSING|PAID_PENDING_CONFIRMATION|SUCCESS|FAILED|PENDING_COD|PARTIALLY_REFUNDED|REFUNDED"
        VARCHAR gateway_reference "gateway order/payment reference"
        VARCHAR gateway_payment_id UK "unique when present"
        VARCHAR idempotency_key "max 120; non-unique lookup since V4"
        TIMESTAMPTZ paid_at
        TEXT failure_reason
        TIMESTAMPTZ created_at
        TIMESTAMPTZ completed_at
    }
    selling_payments {
        UUID id PK
        VARCHAR payment_reference UK "RC-SPAY..."
        UUID selling_request_id "logical M08 reference"
        VARCHAR selling_request_reference
        UUID customer_id "logical identity reference"
        NUMERIC amount ">= 0"
        VARCHAR currency "default INR"
        VARCHAR method "BANK_TRANSFER|UPI|CASH|CHEQUE in service"
        VARCHAR status "COMPLETED|FAILED"
        VARCHAR provider_reference "recorded or SIM-..."
        TEXT failure_reason
        UUID recorded_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ completed_at
    }
    payment_refunds {
        UUID id PK
        VARCHAR refund_reference UK "RC-REF..."
        UUID payment_id FK
        UUID order_id
        UUID user_id
        NUMERIC amount "> 0"
        VARCHAR status "PROCESSING|COMPLETED|FAILED"
        VARCHAR idempotency_key "unique per payment_id when present"
        TIMESTAMPTZ created_at
    }
    payment_webhook_events {
        UUID id PK
        VARCHAR provider
        VARCHAR event_id "unique with provider"
        VARCHAR event_type
        VARCHAR processing_status "PROCESSED|IGNORED|FAILED"
        TIMESTAMPTZ received_at
    }
    payment_audit_logs {
        UUID id PK
        UUID payment_id FK
        UUID refund_id FK
        VARCHAR action
        UUID actor_id
        TIMESTAMPTZ created_at "append-only; trigger blocks UPDATE/DELETE"
    }
```

**Notes:**
- Purchase and selling histories are intentionally separate; there is **no FK relationship** between them. `payment_refunds`, `payment_webhook_events` and `payment_audit_logs` support purchase payments; refunds reference `purchase_payments`.
- V3 adds gateway/COD/idempotency columns to `purchase_payments`, plus `payment_refunds`, `payment_webhook_events` and immutable `payment_audit_logs` (`trg_payment_audit_immutable` rejects UPDATE/DELETE). V4 drops unique `uq_purchase_payments_user_idempotency` and adds non-unique `idx_purchase_payments_user_idempotency (user_id, idempotency_key, created_at DESC) WHERE idempotency_key IS NOT NULL`, so a retry after `FAILED` keeps the old row and can insert a new row with the same key. See module 07 §3.1 for rollback and data-cleanup notes.
- `POST /payments` accepts `Idempotency-Key`; the shared filter rejects keys over 120 characters with 400, caches 2xx-4xx responses, and does not cache 5xx responses. `payment_refunds` has unique partial index `(payment_id, idempotency_key)`; `selling_payments` has no idempotency key.
- Razorpay client, COD, refunds, webhook handling and audit storage exist in source; production Razorpay setup and policy decisions remain OD-07.
- Indexes: purchase `(user_id, created_at DESC)`, `(order_id)`, `(user_id, idempotency_key, created_at DESC)` partial; refunds `(payment_id, created_at DESC)`, `(order_id, created_at DESC)`; selling `(customer_id, created_at DESC)`, `(selling_request_id, created_at DESC)`.
- No cross-service FKs; all `order_id`/`user_id`/`selling_request_id`/`customer_id` are logical references validated via internal APIs (orders) or operations workflow.

---

## 7. M08 Operations — `revocart_operations`

**Migrations:** V1 baseline (`SELECT 1`), V2 `store_and_appointments.sql` (stores 3 seeds + appointments + appointment_history), V3 appointment label columns, V4 `selling_requests.sql` (5 tables).

```mermaid
erDiagram
    stores ||--o{ appointments : "hosts store visit"
    appointments ||--o{ appointment_history : "records"
    selling_requests ||--o{ selling_request_status_history : "history"
    selling_requests ||--o{ selling_request_messages : "messages"
    selling_requests ||--o{ selling_request_attachments : "attachments"
    selling_requests ||--o{ selling_request_audit_logs : "audit"

    stores {
        UUID id PK
        VARCHAR code UK
        VARCHAR name
        VARCHAR address_line1
        VARCHAR address_line2
        VARCHAR city
        VARCHAR state
        VARCHAR pincode
        VARCHAR phone
        VARCHAR email
        VARCHAR working_days
        TIME open_time
        TIME close_time
        INT slot_duration_minutes "> 0"
        INT max_bookings_per_slot "> 0"
        NUMERIC latitude
        NUMERIC longitude
        BOOLEAN active
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    appointments {
        UUID id PK
        UUID selling_request_id UK "logical request reference (no FK)"
        UUID customer_id "logical identity reference"
        UUID store_id FK "required when STORE_VISIT"
        VARCHAR visit_type "HOME_VISIT|STORE_VISIT"
        TIMESTAMPTZ scheduled_start
        TIMESTAMPTZ scheduled_end "must be > start"
        VARCHAR status "SCHEDULED|COMPLETED|CANCELLED|MISSED"
        VARCHAR address_line1
        VARCHAR address_line2
        VARCHAR city
        VARCHAR state
        VARCHAR pincode
        TEXT notes
        INT reschedule_count
        TEXT cancellation_reason
        UUID created_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        VARCHAR selling_request_reference "added V3"
        VARCHAR customer_name "added V3"
        VARCHAR customer_phone "added V3"
        UUID updated_by "added V3"
    }
    appointment_history {
        UUID id PK
        UUID appointment_id FK
        VARCHAR event
        TIMESTAMPTZ previous_start
        TIMESTAMPTZ new_start
        UUID previous_store_id "logical store reference"
        UUID new_store_id "logical store reference"
        TEXT reason
        UUID actor_id
        VARCHAR actor_role
        TIMESTAMPTZ occurred_at
    }
    selling_requests {
        UUID id PK
        VARCHAR request_reference UK
        UUID customer_id "logical identity reference"
        VARCHAR status "AcquisitionStatus string"
        VARCHAR device_category
        VARCHAR brand
        VARCHAR model
        VARCHAR variant
        VARCHAR storage
        INT purchase_year
        VARCHAR imei_serial
        JSONB condition_checklist "default {}"
        TEXT accessories
        TEXT customer_notes
        VARCHAR visit_type "HOME_VISIT|STORE_VISIT"
        UUID preferred_store_id "required when STORE_VISIT"
        DATE preferred_date
        TIMESTAMPTZ preferred_start
        TIMESTAMPTZ preferred_end
        VARCHAR address_line1
        VARCHAR address_line2
        VARCHAR city
        VARCHAR state
        VARCHAR pincode
        VARCHAR customer_name
        VARCHAR customer_phone
        VARCHAR customer_email
        TEXT customer_visible_message
        TEXT internal_notes
        NUMERIC offer_amount ">= 0; online-offer conflict"
        VARCHAR offer_currency "default INR"
        TEXT offer_notes "online-offer conflict"
        TIMESTAMPTZ offer_made_at "online-offer conflict"
        UUID offer_made_by "online-offer conflict"
        INT offer_version "default 0; online-offer conflict"
        VARCHAR customer_decision "ACCEPTED|DECLINED; online-offer conflict"
        TIMESTAMPTZ customer_decision_at "online-offer conflict"
        TEXT customer_decision_note "online-offer conflict"
        TIMESTAMPTZ inspection_started_at
        TIMESTAMPTZ inspection_completed_at
        UUID inspected_by
        VARCHAR inspection_result
        TEXT inspection_findings
        JSONB inspection_tests
        JSONB inspection_photos
        UUID collected_by
        TIMESTAMPTZ collected_at
        VARCHAR collection_receipt
        TEXT rejection_reason
        TEXT cancellation_reason
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    selling_request_status_history {
        UUID id PK
        UUID request_id FK
        VARCHAR from_status
        VARCHAR to_status
        TEXT customer_visible_description
        TEXT internal_note
        UUID actor_id
        VARCHAR actor_role
        TIMESTAMPTZ occurred_at
    }
    selling_request_messages {
        UUID id PK
        UUID request_id FK
        UUID author_id
        VARCHAR author_role
        VARCHAR visibility "CUSTOMER|INTERNAL"
        TEXT message
        TIMESTAMPTZ created_at
    }
    selling_request_attachments {
        UUID id PK
        UUID request_id FK
        UUID uploaded_by
        VARCHAR uploaded_by_role
        VARCHAR attachment_type "IMAGE|DOCUMENT (conflict OD-02)"
        VARCHAR original_filename
        VARCHAR content_type
        BIGINT size_bytes "> 0"
        VARCHAR storage_key UK "random local storage filename"
        TIMESTAMPTZ created_at
    }
    selling_request_audit_logs {
        UUID id PK
        UUID request_id FK
        VARCHAR action
        UUID actor_id
        VARCHAR actor_role
        TEXT details
        TIMESTAMPTZ created_at
    }
```

**Notes:**
- `appointments.selling_request_id` is UNIQUE but **not a database FK** to `selling_requests` (nor is `preferred_store_id` on `selling_requests`). Application logic keeps them consistent; `appointments` also carries denormalized labels (`selling_request_reference`, `customer_name`, `customer_phone`, V3).
- `selling_requests` has `chk_selling_request_store` requiring `preferred_store_id` for `STORE_VISIT`; `appointments` has `CHECK (scheduled_end > scheduled_start)` and same store-visit store requirement. `appointments` has no overlap/booking-capacity constraint beyond config (`max_bookings_per_slot`); booking race conditions are `OPEN BUSINESS DECISION` OD-08/OD-10.
- Online offer columns (`offer_*`, `customer_decision*`) and statuses (`OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED`) conflict with approved face-to-face pricing/no online offer — `OPEN BUSINESS DECISION` D-02/OD-01.
- Attachment constraint allows `IMAGE` and `DOCUMENT`; content types permitted by current service include JPEG/PNG/WebP/PDF with local filesystem storage — conflicts with approved **product photos only** + private S3 (`OPEN BUSINESS DECISION` D-01/OD-02). Metadata only is stored; file bytes exist in local upload dir, not in DB. MinIO/storage config exists in catalog, inventory, orders, operations, support and reporting YAML without SDK/use.
- No immutability trigger on completed selling requests/history/messages/attachments/audit logs (`OPEN BUSINESS DECISION` OD-01/OD-13). No SLA/assignment/workforce/repair tables exist (`PLANNED`; old M02 partner procurement and repair/workforce modules not present).
- Seed stores: 3 rows (`RC-MUM-ANH`, `RC-BLR-IND`, `RC-DEL-CP`).
- `selling_requests.inspection_photos` is JSONB on the request in addition to attachment rows (inspection photos stored as JSON metadata by service; exact payload shape is application-defined).

---

## 8. M09 Support/Notifications — `revocart_support_notification`

**Migrations:** V1 baseline (`SELECT 1`), V2 `notifications_and_support.sql` (3 tables).

```mermaid
erDiagram
    support_tickets ||--o{ support_ticket_messages : "messages"
    support_tickets {
        UUID id PK
        VARCHAR ticket_reference UK
        UUID user_id "logical identity reference"
        VARCHAR subject
        VARCHAR category
        TEXT description
        VARCHAR status "OPEN|IN_PROGRESS|RESOLVED|CLOSED"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        TIMESTAMPTZ resolved_at
    }
    support_ticket_messages {
        UUID id PK
        UUID ticket_id FK
        UUID author_id
        VARCHAR author_role
        TEXT message
        BOOLEAN internal "hidden from customer when true"
        TIMESTAMPTZ created_at
    }
    notifications {
        UUID id PK
        UUID user_id "logical identity reference"
        VARCHAR type
        VARCHAR title
        TEXT message
        VARCHAR related_entity_type
        UUID related_entity_id
        BOOLEAN is_read "conflicts with approved no-buyer-inbox exclusion"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ read_at "conflicts with approved no-buyer-inbox exclusion"
    }
```

**Notes:**
- No support status-history, assignment/priority/SLA, attachment, notification-template, delivery-channel/attempt/log/retry/escalation tables exist (`PLANNED`, OD-03/OD-12/OD-13). There is **no `support_ticket_status_history` table** (earlier module text was inaccurate).
- `notifications` + read/unread API conflict with approved exclusion of buyer notification inbox/read-unread — `OPEN BUSINESS DECISION` D-03/OD-03. Notifications are in-app records only; email/SMS delivery not implemented.
- Indexes: tickets `(user_id, created_at DESC)`, `(status, created_at DESC)`; messages `(ticket_id, created_at ASC)`; notifications `(user_id, created_at DESC)`, `(user_id, is_read)`.

---

## 9. M10 Reporting — `revocart_reporting`

**Migrations:** `V1__initial_schema.sql` (`SELECT 1;`); `V2__report_snapshots.sql` (`report_snapshots`, 1 table).

**Snapshot table:** `report_snapshots` stores generated report snapshot data (M10 V2, 1 table). M10 also aggregates owning-service internal stats endpoints via `RestClient`. Prior audit recorded startup failure (missing `RestClient.Builder` bean); Phase C added an explicit builder bean, so source wiring is repaired but runtime remains `NOT VERIFIED` (`PARTIALLY IMPLEMENTED`, D-04). Planned event-driven read models/report export tables (`PLANNED`, OD-12/OD-13) do not exist.

---

## 10. Cross-Service Logical References (Not Database Foreign Keys)

| Source column | Target | Resolution mechanism | Status |
|---|---|---|---|
| M05 `cart_items.product_id` | M03 `catalog_products.id` | Catalog internal `GET /internal/v1/catalog/products/{id}` | `IMPLEMENTED` |
| M06 `orders.user_id`, `order_status_history.actor_id` | M01 `user_accounts.id` | JWT subject stored as UUID | `IMPLEMENTED` (logical) |
| M06 `order_items.product_id` | M03 `catalog_products.id` | Snapshot stored in `order_items`; no stock restore (reservation release is owned by M04) | `IMPLEMENTED` |
| M06 `orders.reservation_reference` | M04 `inventory_reservations.reservation_reference` | Inventory internal commit/release by opaque reference | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M05 checkout reservation reference | M04 `inventory_reservations` / M06 `orders.reservation_reference` | M05 creates M04 reservation and passes the same reference to M06 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M07 `purchase_payments.order_id`, `order_number`, `user_id` | M06 orders / M01 user | Orders internal API lookup; JWT ownership filter | `IMPLEMENTED` |
| M07 `selling_payments.selling_request_id`, `customer_id` | M08 selling request / M01 user | Operations internal API call; customer JWT filter | `IMPLEMENTED` |
| M04 `inventory_devices.catalog_product_id`/`sku`; `inventory_stock_items.catalog_product_id` | M03 catalog | Catalog internal product lookup; no stock adjustment callback | `IMPLEMENTED` |
| M04 `warehouses.store_id` | M08 `stores.id` | Logical reference only; admin mapping endpoint; M04 never queries M08 | `IMPLEMENTED` (source) / `NOT VERIFIED` |
| M04 `inventory_devices.selling_request_id`, customer fields | M08 selling request | Operations calls inventory internal intake; unique idempotency | `IMPLEMENTED` |
| M08 `selling_requests.customer_id`, `preferred_store_id`; `appointments.*` | M01 user / M08 stores | App validation; no DB FK for some cross-table links | `IMPLEMENTED` |
| M08 `selling_request_attachments.storage_key` | Local filesystem `REVOCART_UPLOAD_DIR` | Operations `AcquisitionUploadService` | `PARTIALLY IMPLEMENTED` / OD-02 (private S3 `PLANNED`) |
| M09 `notifications.user_id`; `support_tickets.user_id` | M01 user | JWT/ownership filters | `IMPLEMENTED` |
| M10 all stats | M01/M03/M04/M06/M07/M08/M09 internal stats | Synchronous HTTP `RestClient` + `X-Internal-Token` | `PARTIALLY IMPLEMENTED` (source wiring repaired D-04; runtime `NOT VERIFIED`) |

No cross-service foreign keys, shared databases, or distributed transactions exist. Cross-service consistency relies on synchronous internal REST calls without configured timeouts/retries (see `03` §3–4 and `07`).
