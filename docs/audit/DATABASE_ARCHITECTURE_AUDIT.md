# RevoCart Database Architecture Audit

**Audit date:** 2026-12-15
**Method:** Migration SQL inspection, entity/repository and JDBC code scan, configuration review, live PostgreSQL schema verification from isolated smoke databases, pre-existing local database verification. No migrations, data, or schemas were modified; smoke databases were dropped afterward and pre-existing databases were verified unchanged.

---

## 1. Ownership Model & Isolation

- **Database-per-service:** 9 business services each own a distinct PostgreSQL database on the shared local PostgreSQL instance; infrastructure apps (Eureka/Gateway) own no database.
- `docker/postgres/init-databases.sql` provisions exactly 9 databases:
  `revocart_identity`, `revocart_catalog_search`, `revocart_inventory_refurb`, `revocart_pricing_checkout`, `revocart_order_fulfillment`, `revocart_payments`, `revocart_operations`, `revocart_support_notification`, `revocart_reporting`.
- Each service connects only to its own database via its own datasource URL; no service SQL references another service's schema/database; **no cross-service foreign keys or shared JPA entities** found.
- Cross-service references are opaque UUIDs/reference strings persisted locally (e.g., `cart_items.product_id`, `orders.user_id`, `order_items.product_id`, `purchase_payments.order_id`, `selling_payments.selling_request_id`, `inventory_devices.selling_request_id/catalog_product_id`, `notifications.user_id`, `support_tickets.user_id`) with no DB-level referential integrity across boundaries — consistency is application responsibility.
- A legacy local database `revocart_partner_procurement` exists on this workstation PostgreSQL instance but is **not** provisioned by the current init script and is not referenced by active services. M02 is retired.
- Pre-existing local `revocart_identity` was at Flyway max version **V6** with 0 user accounts before smoke (V7/V8 unapplied on that untouched local DB); all other pre-existing service DBs had 0 public tables. Smoke used separate `revocart_smoke_*` databases which applied all migrations (V1–V8 identity etc.); after cleanup those smoke DBs were dropped and pre-existing state verified unchanged.

---

## 2. Per-Service Database Summary

| Module | Database | Migrations (25 total) | Tables (domain + flyway metadata) | Access style | Transaction annotations (main code) |
|---|---|---|---:|---|---:|
| M01 identity | `revocart_identity` | V1–V8 (8) | 12 domain tables + `flyway_schema_history` | JPA/Hibernate: 12 `@Entity` files, 12 repositories; 1 JDBC-template file (audit/admin queries) | 19 `@Transactional` occurrences |
| M03 catalog | `revocart_catalog_search` | V1–V2 (2) | `catalog_products` + flyway | JdbcTemplate (1 file); no entities/repos | 10 |
| M04 inventory | `revocart_inventory_refurb` | V1–V2 (2) | 6 tables + flyway | JdbcTemplate (1 file) | 18 |
| M05 pricing/checkout | `revocart_pricing_checkout` | V1–V2 (2) | 2 tables + flyway | JdbcTemplate (1 file) | 7 |
| M06 orders | `revocart_order_fulfillment` | V1–V2 (2) | 3 tables + flyway | JdbcTemplate (1 file) | 10 |
| M07 payments | `revocart_payments` | V1–V2 (2) | 2 tables + flyway | JdbcTemplate (1 file) | 8 |
| M08 operations | `revocart_operations` | V1–V4 (4) | 8 tables + flyway | JdbcTemplate (3 files) | 40 |
| M09 support/notifications | `revocart_support_notification` | V1–V2 (2) | 3 tables + flyway | JdbcTemplate (2 files) | 15 |
| M10 reporting | `revocart_reporting` | V1 (1) | no domain tables; only flyway | No JdbcTemplate/entity/repository usage in code | 0 |

All 9 services configure:
- HikariCP `maximum-pool-size: 10`, `minimum-idle: 2`, `connection-timeout: 5000`.
- JPA `open-in-view: false`, `hibernate.ddl-auto: validate` (even services with no entities), `format_sql: false`.
- Flyway enabled with `classpath:db/migration`.
- PostgreSQL JDBC URL `jdbc:postgresql://${POSTGRES_HOST:localhost}:${POSTGRES_PORT:5432}/<service_db>`; `POSTGRES_USER` / `POSTGRES_PASSWORD` env or local defaults (catalog has empty default for password; `.env.example` uses local placeholders).

---

## 3. Detailed Schema, Constraints & Indexes (verified from migrations + live smoke DB)

### 3.1 M01 Identity — `revocart_identity`
- **Migrations:** V1 identity tables; V2 sessions & audit; V3 seed public roles/base permissions (historical legacy seed including PARTNER); V4 enforce immutable audit logs (trigger/function); V5 seed role permissions/admin defaults; V6 outbox retry tracking; V7 outbox replay audit + permissions; V8 consolidate public roles (`ADMIN`,`BUYER`, removes PARTNER, updates BUYER description).
- **Live tables:** `user_accounts`, `roles`, `permissions`, `user_roles`, `role_permissions`, `user_permissions`, `refresh_sessions`, `otp_challenges`, `identity_audit_logs`, `outbox_events`, `outbox_replay_audit`, `processed_events`, plus `flyway_schema_history`.
- **Key constraints/indexes:** role code check `chk_role_code` ended as `CHECK (code IN ('ADMIN','BUYER'))` after V8; account status checks; OTP checks; outbox status/retry checks; unique constraints: email, phone, permission code, role code, refresh token hash (unique token_hash), outbox/replay identifiers; intra-DB FKs between users/roles/permissions/assignments/sessions/audit where applicable; append-only trigger on `identity_audit_logs` rejecting UPDATE/DELETE (V4); indexes on audit target, outbox pending retry (`(status, next_retry_at, created_at)`), etc.
- **Runtime migration evidence:** smoke identity DB applied V1–V8; roles only `ADMIN`/`BUYER`; outbox 7 rows PUBLISHED.
- **Caveat:** pre-existing developer `revocart_identity` DB currently at Flyway V6 (untouched); it would still allow legacy PARTNER role until V7/V8 are applied by starting identity against it. Current migration chain correctly consolidates on a fresh DB.

### 3.2 M03 Catalog — `revocart_catalog_search`
- **Migrations:** V1 initial schema; V2 `catalog_products` with seed products.
- **Live tables:** `catalog_products` only (+ flyway).
- **Key constraints/indexes:** unique SKU; `product_type CHECK IN ('NEW','REFURBISHED')`; `status CHECK IN ('ACTIVE','INACTIVE')`; non-negative price/stock checks; indexes for listing/filtering (verified live schema). No FKs (single table).
- **Note:** product images stored as URL string only; categories/brands are derived distinct values/facets, no separate category/brand tables.

### 3.3 M04 Inventory — `revocart_inventory_refurb`
- **Migrations:** V1 initial schema; V2 inventory management.
- **Live tables:** `warehouses`, `supplier_stock_receipts`, `inventory_devices`, `inventory_quality_checks`, `inventory_refurbishment_tasks`, `inventory_movements` (+ flyway).
- **Key constraints/indexes:** check constraints for source (`SUPPLIER_STOCK`/`CUSTOMER_ACQUISITION`), device status, condition grade, quality/refurb status/check; unique unit code, case-insensitive unique IMEI/serial (partial indexes), unique `selling_request_id` for acquired devices, unique supplier receipt reference, unique warehouse code; intradb FKs from quality checks/refurb tasks/movements to devices, receipts/devices to warehouses, with cascades where defined; indexes for device listing/stats (status, source, warehouse, catalog product).

### 3.4 M05 Pricing/Checkout — `revocart_pricing_checkout`
- **Migrations:** V1 initial schema; V2 cart and checkout.
- **Live tables:** `carts`, `cart_items` (+ flyway).
- **Key constraints/indexes:** `carts.customer_id UNIQUE` (one cart per customer); `cart_items.cart_id FK → carts(id) ON DELETE CASCADE`; `quantity > 0` check; `unit_price >= 0` check; unique `(cart_id, product_id)`; index `idx_cart_items_cart_id`. Product fields (sku/name/brand/image/product_type/unit_price/currency) are **snapshot copies** in `cart_items` by design at add-to-cart time (catalog re-checked on add; checkout fetches fresh catalog details? Place order uses current catalog product; snapshot duplication is intentional for display/order lines).

### 3.5 M06 Orders — `revocart_order_fulfillment`
- **Migrations:** V1 initial schema; V2 orders.
- **Live tables:** `orders`, `order_items`, `order_status_history` (+ flyway).
- **Key constraints/indexes:** `orders.order_number UNIQUE`; subtotal/shipping_fee/total `>= 0` checks; `order_items.order_id FK → orders(id) ON DELETE CASCADE`; unit_price/line_total `>= 0`, quantity `> 0`; `order_status_history.order_id FK → orders(id) ON DELETE CASCADE`; indexes `idx_orders_user_id (user_id, created_at DESC)`, `idx_orders_status (status, created_at DESC)`, `idx_order_items_order_id`, `idx_order_status_history_order (order_id, occurred_at)`; shipping PII columns (name/phone/address/city/state/pincode) stored plaintext; **order_items snapshots product sku/name/image/product_type/unit_price** — intentional immutable order snapshot, not a shared catalog entity.
- **Status values** enforced in application state machine (not DB check constraint): `PENDING_PAYMENT`, `CONFIRMED`, `PACKED`, `SHIPPED`, `DELIVERED`, `CANCELLED`.

### 3.6 M07 Payments — `revocart_payments`
- **Migrations:** V1 initial schema; V2 payments.
- **Live tables:** `purchase_payments`, `selling_payments` (+ flyway).
- **Key constraints/indexes:** `payment_reference` unique; amount >= 0 check; status checks (`PROCESSING`,`SUCCESS`,`FAILED` for purchase; `COMPLETED`,`FAILED` for selling as implemented); no FKs (cross-DB references to orders/operations are opaque UUIDs); indexes on user/customer/order/request/created_at for listings (verified live schema).
- **Gaps:** no unique constraint preventing multiple `SUCCESS` payments for the same order; no refund/chargeback table; provider/gateway reference stored as plain string (currently `SIM-…`); no immutable ledger/audit table.

### 3.7 M08 Operations — `revocart_operations`
- **Migrations:** V1 initial schema; V2 store and appointments; V3 appointment visit type/request; V4 selling requests.
- **Live tables:** `stores`, `appointments`, `appointment_history`, `selling_requests`, `selling_request_attachments`, `selling_request_messages`, `selling_request_status_history`, `selling_request_audit_logs` (+ flyway).
- **Key constraints/indexes:** FKs internal with cascades (appointment history/messages/status history/audit/attachments → parent entities); check constraints for visit type, store/offer/decision/status values; unique selling request reference, unique store code, unique appointment per request, unique attachment storage key; indexes on status/created/customer etc.; stored customer/device/visit details, offer/collection/payment fields, upload metadata (original filename, storage key, content type, size, uploader). No cross-DB FK to inventory/payments; linkage via opaque references.
- **Upload metadata** vs local filesystem file: DB stores `storage_key` matching locally stored randomized filename; deleting/cleanup not automated.

### 3.8 M09 Support/Notifications — `revocart_support_notification`
- **Migrations:** V1 initial schema; V2 notifications and support.
- **Live tables:** `notifications`, `support_tickets`, `support_ticket_messages` (+ flyway).
- **Key constraints/indexes:** `support_tickets.ticket_reference UNIQUE`; ticket status `CHECK IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')`; `support_ticket_messages.ticket_id FK → support_tickets(id) ON DELETE CASCADE`; indexes `idx_notifications_user (user_id, created_at DESC)`, `idx_notifications_unread (user_id, is_read)`, `idx_support_tickets_user`, `idx_support_tickets_status`, `idx_support_messages_ticket`; notifications/messages store content plaintext; `is_read`/`read_at` tracked; no delivery status/channel table (in-app only).

### 3.9 M10 Reporting — `revocart_reporting`
- **Migrations:** V1 initial schema only.
- **Live tables:** `flyway_schema_history` only; **no domain tables** (stateless aggregation design).
- **Runtime:** migration applied, but service fails startup before serving; DB connectivity itself is configured normally.

---

## 4. Duplicated / Snapshot Data Verification

- **No shared entities or cross-service tables.** Each service maps only its own tables.
- **Intentional snapshots:**
  - `cart_items` duplicates product display/price fields (sku, name, brand, image_url, product_type, unit_price, currency) from catalog at add-to-cart time; refreshed/validated during cart/checkout flow via catalog internal calls.
  - `order_items` snapshots product sku/name/image/product_type/unit_price at order creation (immutable order line record; typical design, not an ownership violation).
  - `inventory_devices` copies acquisition/device fields from operations selling request at intake (`selling_request_id` unique cross-service key, brand/model/variant/IMEI/acquisition cost).
  - `notifications`/`support` store user UUID copies; `payments` stores order/selling request references and order numbers; no cross-DB FK.
- These are application-managed projections/snapshots; drift risk exists without events (Kafka only identity), e.g., catalog name updates do not reflect in existing carts/orders (expected for order history) but cart display refresh depends on live calls.

---

## 5. Migration Consistency & Operational State

- 25 migration files, sequential naming per service (`V1..V8` identity, `V1..V2` catalog/inventory/pricing/orders/payments/support, `V1..V4` operations, `V1` reporting).
- Flyway enabled in every service; smoke startup applied all migrations for reachable services (including reporting V1 before its bean failure).
- Historical identity V1/V3/V5 retain legacy `PARTNER` seeds for migration immutability; V8 removes them/migrates assignments/enforces two-role check. Fresh smoke DB verified V8 applied and only `ADMIN`/`BUYER` allowed.
- Pre-existing local `revocart_identity` at V6 (0 users, legacy role state) is stale relative to current migrations; untouched by audit. Starting current identity against it would apply V7/V8; this is expected upgrade behavior.
- No rollback/down migrations, no migration checksums issue observed; no Flyway `clean` usage in runtime config. `docker/postgres/init-databases.sql` creates 9 DBs; legacy `revocart_partner_procurement` DB on local instance is outside repo init and should be cleaned by owner separately (not dropped during audit).

---

## 6. Transaction Boundaries & Pools

- **Local transactions:** `@Transactional` used extensively per service (counts in summary table); identity complex flows (auth/outbox/audit/admin) are transactional; others annotate service methods around JDBC writes.
- **Remote calls inside `@Transactional`:** verified in inventory (refurbishment/approve/scrap methods), operations (many lifecycle/payment/notification methods), orders (payment confirm/cancel/admin status), payments (payment create/order confirm), pricing/checkout (cart/checkout/placeOrder). This holds DB connections/row locks across HTTP calls; no distributed transaction/2PC/saga/outbox (except identity Kafka outbox) compensates remote commits.
- **Compensation:** pricing checkout attempts stock restore/order compensation on failure; payment marks local FAILED if order confirm call fails; operations relies on transactional rollback for completion + idempotent inventory intake; paid-cancel does not compensate payment. No automated reconciliation.
- **Pooling:** uniform Hikari max pool 10, min idle 2, connection timeout 5000 ms across all 9 services; no per-service tuning/metrics export/datasource proxy; `open-in-view: false` avoids session-per-request holding.
- **Isolation/constraints:** no explicit isolation level configuration (PostgreSQL defaults READ COMMITTED); status transitions checked in application code with conditional UPDATEs in some services; unique constraints prevent duplicate natural keys but not duplicate successful payments per order.
- **JPA usage:** only identity uses JPA entities/repositories plus `EntityManager` native advisory lock in `AdminLockoutGuard` for permission-management serialization; other services use plain `JdbcTemplate` with SQL; identity audit log immutability enforced by DB trigger in addition to appending via repository.

---

## 7. Distributed Consistency Risks

| Risk | Evidence | Impact |
|---|---|---|
| Cross-service dual writes in local TX | Checkout stock decrement + order create; payment insert + order confirm + payment status; acquisition completion + inventory intake + selling payment/notification | Partial commits on crash/network failure after remote success; compensation incomplete |
| No outbox/saga outside identity | Only identity has `outbox_events`; other services rely on sync HTTP | At-most-once/lost side effects; notifications swallowed on failure |
| Paid order cancellation/refund gap | Orders cancel restores stock; payment remains `SUCCESS`; no refund state/API | Financial/reporting inconsistency (runtime verified) |
| Duplicate payment race | Pre-insert count check, no DB unique guarantee for successful payment per order | Concurrent pays could create two successful payments |
| Opaque cross-DB references | No FKs across services; no referential checks against deleted/orphan rows | Orphan references possible (e.g., product deleted/inactivated after cart snapshot; handled by app checks) |
| Snapshot drift | cart/order snapshots of product data; no catalog event sync | Stale cart/order display vs catalog (orders expected immutable; carts refreshed via API calls) |
| Local filesystem + DB metadata | Attachment row insert/file write not atomic; best-effort delete on failed insert (`deleteQuietly`) | Orphan file/row possible on crash; no reconciliation |
| Stale local DB migration | Pre-existing local `revocart_identity` at V6 with legacy PARTNER role | Local dev/running old instance could allow legacy role until migrations V7/V8 applied |

---

## 8. Data Security & Privacy Observations

- **Sensitive data stored plaintext:** identity emails/phones/password hashes (BCrypt — fine), OTP hashes (BCrypt), refresh token hashes (SHA-256 — fine); orders shipping name/phone/address; operations customer details/device IMEI/serial and attachment metadata; inventory IMEI/serial; support messages/notifications content. No column-level encryption, masking, tokenization, or data-retention/cleanup jobs.
- **No DB credentials in SQL/docs beyond local env template**; audit does not reproduce credentials. No database-level role separation per service (single Postgres user used by all services in local setup) — production should use per-service DB roles/least privilege.
- **Audit logs:** identity append-only audit trigger good; operations/order histories append-style but not DB-enforced immutable; payment has no immutable ledger.
- **Backups/DR:** no backup scripts/policies/restore runbooks in repo; local Docker volume only.

---

## 9. Recommendations

1. Add DB constraints enforcing business invariants that are currently app-only (e.g., unique successful purchase payment per order; order status check or explicit history integrity; acquisition status values if desired).
2. Adopt outbox/saga or idempotent compensation for cross-service writes; move remote calls outside local transactions or keep them short with explicit timeouts.
3. Implement refund/payment state consistency with order cancellation; add financial ledger/audit.
4. Add per-service DB users with least privilege; encrypt/mask PII/IMEI at rest; define retention and deletion for attachments/notifications/audit.
5. Keep all environments migrated through latest Flyway version (V8 for identity); clean up legacy partner DB outside active scripts after owner approval.
6. Add backup/restore/DR procedures and monitor Flyway/migration state in deployment pipeline.
7. Remove unused JPA configuration in JDBC services to avoid confusion; standardize migration/index documentation.
