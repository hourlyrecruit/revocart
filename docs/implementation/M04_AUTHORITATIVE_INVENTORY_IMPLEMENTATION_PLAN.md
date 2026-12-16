# M04 Authoritative Inventory Implementation Plan (OD-08)

**Date:** 2026-12-16
**Status:** `IMPLEMENTED` (source) / `NOT VERIFIED` (runtime)
**Decision:** OD-08 direction approved — M04 Inventory is the single source of truth for stock, availability, movements, reservations and adjustments. M03 Catalog keeps product master data only.
**Execution:** No Maven build, automated test, Testcontainers run, Flyway migration, API test or service startup was executed. Every runtime statement below is source-derived and unverified.
**Layering (2026-12-16):** M04 now has real JPA entities for all 12 tables, Spring Data JPA repositories with pessimistic-lock/native upsert queries, explicit mapper components, top-level request/response DTO records, service interfaces (`InventoryService`, `InventoryStockService`) with implementations in `service/impl`, controllers using `@Valid`, and `V4__inventory_integrity_constraints.sql`. No layer contains only scaffolding.

---

## 1. Scope and Non-Goals

### 1.1 In scope

- Remove the dual catalog/inventory stock source and the catalog stock-adjustment API.
- Authoritative quantity stock **and** serialized device stock in M04.
- Explicit M04 inventory-location to M08 store mapping (no cross-database access).
- Concurrency-safe checkout reservations with configurable expiry, commit and release.
- Order integration: reservation reference on orders, commit on payment confirmation, release on cancellation.
- Supplier quantity receipts, customer-acquisition intake, admin receipts/adjustments/transfers.
- Auditable stock movements: source, reason, actor, timestamp, reference.
- Configurable low-stock thresholds (product/variant/location) and a low-stock query.

### 1.2 Out of scope / not decided here

- Exact business reservation TTL and payment-failure/late-payment transitions.
- Store routing/serviceability at checkout (no approved store-selection rule).
- Transfer approval workflow, partial transfers or transfer orders.
- Low-stock notification recipients/channels (OD-03) and supplier master/PO/payments (OD-09).
- Outbox/idempotency-key redesign, remote-call timeouts/retries (OD-13), fine-grained permissions (OD-05).
- Frontend/Admin UI (none exists in this repository), builds, tests, migrations or deployments.
- Any resolution of OD-01/OD-02/OD-03/OD-07/OD-09/OD-10/OD-11/OD-12/OD-13 behavior.

---

## 2. Architecture Decisions Applied

| # | Decision | Implementation |
|---|---|---|
| 1 | M04 is stock authority | Catalog `stock_quantity` dropped; catalog stock endpoint removed; availability/movements/reservations live only in M04 |
| 2 | Two inventory models | `inventory_product_configs.inventory_model` = `SERIALIZED` or `QUANTITY`; unconfigured products default to quantity model unless serialized devices exist |
| 3 | Store master stays in M08 | M04 `warehouses` gets `location_type` + nullable unique `store_id` (logical reference only) |
| 4 | Checkout must reserve, not decrement | M05 creates an M04 reservation, passes an opaque reference to M06, releases on order-create failure |
| 5 | Payment/cancel lifecycle | M06 commits on payment confirmation; buyer/admin cancellation releases (active hold or committed sale) |
| 6 | Expiry is asynchronous but safe | Scheduled job releases `ACTIVE` reservations past `expires_at`; reserve/commit/release lock rows |
| 7 | Amounts stay in the owning service | M04 records quantity/cost/currency; it does not compute order totals |
| 8 | Audit every mutation | `inventory_stock_movements` and `inventory_movements` record type, deltas, balances, reference, reason, actor, role, timestamp |
| 9 | Seed continuity | Catalog V2 seed quantities are imported once at `MAIN-WH` with `OPENING_BALANCE` movements |

---

## 3. Schema Changes

### 3.1 Catalog service (`revocart_catalog_search`)

`V3__remove_catalog_stock_authority.sql`:

- Drops `catalog_products.stock_quantity`.
- No catalog-side stock counter, reservation table or adjustment endpoint remains.
- Product master fields (SKU, name/brand/category, type, price/currency, status, image, specs, featured, timestamps) are unchanged.

### 3.2 Inventory service (`revocart_inventory_refurb`)

`V3__inventory_authority_and_reservations.sql` adds six tables and two column groups. `V4__inventory_integrity_constraints.sql` adds the device reservation-link check constraint and supporting indexes (no new tables).

#### Locations

| Column | Definition |
|---|---|
| `warehouses.location_type` | `VARCHAR(20) NOT NULL DEFAULT 'WAREHOUSE'`, `CHECK IN ('WAREHOUSE','STORE')` |
| `warehouses.store_id` | `UUID NULL`; unique partial index `uq_warehouses_store_id` where not null |

`MAIN-WH` (`40000000-0000-0000-0000-000000000001`) remains the default location. M08 store IDs (`80000000-0000-0000-0000-000000000001..003`) can be mapped by an admin; M04 never queries M08.

#### `inventory_product_configs`

| Column | Definition |
|---|---|
| `catalog_product_id` | `UUID PRIMARY KEY` (logical M03 reference) |
| `inventory_model` | `VARCHAR(20) NOT NULL CHECK IN ('SERIALIZED','QUANTITY')` |
| `low_stock_threshold` | `INT NOT NULL DEFAULT 0 CHECK >= 0` |
| `created_at`, `updated_at` | `TIMESTAMPTZ NOT NULL DEFAULT NOW()` |

#### `inventory_stock_items`

Aggregate quantity stock, one row per product + variant + location.

| Column | Definition |
|---|---|
| `id` | `UUID PRIMARY KEY` |
| `catalog_product_id` | `UUID NOT NULL` (logical M03 reference) |
| `variant_key` | `VARCHAR(64) NOT NULL DEFAULT ''` |
| `warehouse_id` | `UUID NOT NULL REFERENCES warehouses(id)` |
| `sku` | `VARCHAR(64)` |
| `on_hand_quantity` | `INT NOT NULL DEFAULT 0 CHECK >= 0` |
| `reserved_quantity` | `INT NOT NULL DEFAULT 0 CHECK >= 0` and `<= on_hand_quantity` |
| `low_stock_threshold` | `INT NOT NULL DEFAULT 0 CHECK >= 0` (location/variant level) |
| `last_unit_cost`, `currency` | `NUMERIC(12,2)`, `VARCHAR(3) NOT NULL DEFAULT 'INR'` |
| `version` | `INT NOT NULL DEFAULT 0` (optimistic version bump on writes) |
| `created_at`, `updated_at` | Timestamps |

Constraints/indexes: unique `(catalog_product_id, variant_key, warehouse_id)`; product/warehouse indexes; partial index for non-zero thresholds.

#### `inventory_stock_movements`

Append-only-by-convention audit table for quantity stock.

| Column | Definition |
|---|---|
| `stock_item_id` | `UUID NOT NULL REFERENCES inventory_stock_items(id)` |
| `movement_type` | `VARCHAR(40) NOT NULL` (see Section 9) |
| `quantity_delta`, `reserved_delta` | Signed integer deltas |
| `on_hand_after`, `reserved_after` | Resulting balances (`NOT NULL`) |
| `unit_cost`, `currency` | Optional cost capture |
| `reference_type`, `reference_id` | Source document (`RESERVATION`, `TRANSFER`, `RECEIPT`, `BOOTSTRAP`, `ADJUSTMENT`, ...) |
| `reason` | `VARCHAR(255)` |
| `actor_id`, `actor_role` | Actor (`SYSTEM` when automated) |
| `created_at` | `TIMESTAMPTZ NOT NULL DEFAULT NOW()` |

Indexes: `(stock_item_id, created_at)`, `(reference_type, reference_id)`.

#### `inventory_stock_transfers`

Immediate admin transfer document for quantity stock.

| Column | Definition |
|---|---|
| `transfer_reference` | `VARCHAR(40) NOT NULL UNIQUE` (`TRF-yyyyMMdd-...`) |
| `catalog_product_id`, `variant_key` | Product/variant |
| `from_warehouse_id`, `to_warehouse_id` | Location FKs; check ensures they differ |
| `quantity` | `INT NOT NULL CHECK > 0` |
| `status` | `VARCHAR(20) NOT NULL DEFAULT 'COMPLETED' CHECK IN ('COMPLETED','CANCELLED')` |
| `note`, `actor_id`, `created_at` | Audit fields |

A transfer writes `TRANSFER_OUT` on the source item and `TRANSFER_IN` on the destination item in one transaction. Partial/multi-step approval is not implemented.

#### `inventory_reservations`

| Column | Definition |
|---|---|
| `reservation_reference` | `VARCHAR(64) NOT NULL UNIQUE` (client-supplied or generated `RES-...`) |
| `reference_type` | `CHECK IN ('CHECKOUT','ORDER')` |
| `reference_id`, `customer_id` | Optional logical references |
| `status` | `CHECK IN ('ACTIVE','COMMITTED','RELEASED','EXPIRED')` |
| `expires_at` | `TIMESTAMPTZ NOT NULL` |
| `committed_at`, `released_at`, `release_reason` | Lifecycle audit |
| `created_at`, `updated_at` | Timestamps |

Indexes: `(status, expires_at)` for expiry scanning; `(reference_type, reference_id)`.

#### `inventory_reservation_items`

| Column | Definition |
|---|---|
| `reservation_id` | FK with `ON DELETE CASCADE` |
| `line_type` | `CHECK IN ('SERIALIZED','QUANTITY')` |
| `catalog_product_id` | Logical M03 reference |
| `inventory_device_id` | FK, serialized target only |
| `stock_item_id` | FK, quantity target only |
| `warehouse_id` | Location at reservation time |
| `quantity` | `> 0`; exactly `1` for serialized lines |
| `created_at` | Timestamp |

A check constraint enforces the target shape: serialized lines have a device and no stock item with quantity 1; quantity lines have a stock item and no device.

#### Device lifecycle

- Status check extended to `INTAKE_PENDING`, `REFURBISHMENT_REQUIRED`, `REFURB_IN_PROGRESS`, `QUALITY_APPROVAL`, `AVAILABLE`, `RESERVED`, `SOLD`, `SCRAPPED`.
- Added `reserved_by_reservation_id UUID` and `reserved_at TIMESTAMPTZ` with a partial index.
- `RESERVED`/`SOLD` devices cannot be scrapped or moved.
- `SOLD` retains `reserved_by_reservation_id` so a cancellation can return the same unit to `AVAILABLE`.

#### Seeds

- 8 `inventory_product_configs` rows (`30000000-...0001..0008`, model `QUANTITY`).
- 8 `inventory_stock_items` rows (`44000000-...0001..0008`) at `MAIN-WH` with quantities `12, 10, 8, 6, 5, 7, 15, 9`.
- 8 `OPENING_BALANCE` movements (`45500000-...0001..0008`), `reference_type = 'BOOTSTRAP'`, `actor_role = 'SYSTEM'`.
- Non-seed deployments must import existing stock once through the admin receipt/adjustment API; nothing is inferred.

### 3.3 Orders service (`revocart_order_fulfillment`)

`V3__order_inventory_reservations.sql`:

- Adds nullable `orders.reservation_reference` with a partial unique index where not null.
- Reference is opaque to M06; reservation state remains authoritative in M04.

### 3.4 Pricing service (`revocart_pricing_checkout`)

- No schema change. M05 stores no reservation; `carts`/`cart_items` only.

---

## 4. Inventory Model Resolution

`productModel(catalogProductId)`:

1. If `inventory_product_configs` has a row, return its `inventory_model`.
2. Otherwise, if serialized `AVAILABLE`/`RESERVED` devices exist for the product **and** there are no quantity stock rows, treat as `SERIALIZED` (backward compatibility with device-only deployments).
3. Otherwise, default to `QUANTITY`.

Rules:

- Quantity receipts, adjustments and transfers call `requireQuantityModel`; products configured/detected as `SERIALIZED` are rejected.
- Serialized reservation selects only `AVAILABLE` devices, oldest first.
- Availability reports both models, so a catalog product can theoretically carry both; operators are expected to use one model per product.

---

## 5. API Surface

All admin endpoints require `ROLE_ADMIN`. All internal endpoints require a constant-time `X-Internal-Token` check; `/internal/**` is `permitAll` at the security-filter level and protected by that token in the controller. Public availability is anonymous.

### 5.1 Admin (`/api/v1/admin/inventory`)

| Method | Path | Behavior |
|---|---|---|
| GET | `/devices`, `/devices/{id}`, `/stats` | Existing device list/detail/stats; stats extended with quantity and low-stock counts |
| POST | `/supplier-stock` | Serialized supplier receipt + device units (existing) |
| POST | `/devices/{id}/inspection`, `/quality-checks`, `/refurbishment/start`, `/refurbishment/complete`, `/approve`, `/scrap`, `/move` | Existing lifecycle; approval/scrap no longer call catalog stock; reserved/sold units protected |
| GET | `/warehouses` | Inventory locations with type/store mapping |
| POST | `/warehouses` | Create location (`WAREHOUSE`/`STORE`, optional `storeId`; `STORE` mapping can be added later) |
| POST | `/warehouses/{id}/store-mapping` | Map/unmap a location to an M08 store (unique; null `storeId` clears the mapping) |
| GET | `/stock` | Quantity stock filtered by product/warehouse/store; includes available and effective threshold |
| GET | `/stock/low-stock` | Items at/below effective threshold; optional `storeId` |
| POST | `/stock/receipts` | Quantity receipt (supplier, invoice, product/variant/SKU, quantity, unit cost, currency, location) |
| POST | `/stock/adjustments` | Manual signed adjustment with reason/reference (default reason recorded when blank); cannot reduce below reserved |
| POST | `/stock/transfers` | Immediate quantity transfer with OUT/IN movements and transfer document |
| PUT | `/stock/thresholds` | Set item-level threshold (product + variant + location) |
| GET/PUT | `/stock/product-configs/{catalogProductId}` | Read/set inventory model and product threshold |

### 5.2 Internal (`/internal/v1/inventory`)

| Method | Path | Behavior |
|---|---|---|
| GET | `/stats` | Reporting stats including quantity on-hand/reserved/available and low-stock count |
| GET | `/availability/{catalogProductId}?storeId=` | Authoritative availability for checkout/catalog |
| GET | `/stock?catalogProductId=&warehouseId=&storeId=` | Quantity stock lookup |
| POST | `/reservations` | Idempotent-by-reference reservation create |
| GET | `/reservations/{reference}` | Reservation state |
| POST | `/reservations/{reference}/commit` | Idempotent sale commit |
| POST | `/reservations/{reference}/release` | Release/restore with optional reason |
| POST | `/acquired-devices` | Idempotent customer-acquisition intake (existing) |
| GET | `/acquired-devices/{sellingRequestId}` | Intake lookup (existing) |

### 5.3 Public (`/api/v1/inventory/availability`)

| Method | Path | Behavior |
|---|---|---|
| GET | `/{catalogProductId}?storeId=` | Combined serialized + quantity availability, `purchasable` flag |
| GET | `?productIds=...&storeId=` | Batch form; `productIds` is required by Spring (missing parameter currently surfaces as 500 through the global catch-all) |

Availability shape: `catalogProductId`, `storeId`, `availableUnits`, `reservedUnits`, `totalTrackedUnits`, `serializedAvailableUnits`, `serializedReservedUnits`, `quantityOnHandUnits`, `quantityReservedUnits`, `quantityAvailableUnits`, `inventoryModel`, `purchasable`.

---

## 6. Reservation Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: reserve (row-locked)
    ACTIVE --> COMMITTED: commit (payment confirmed)
    ACTIVE --> RELEASED: release (order-create failure / cancellation)
    ACTIVE --> EXPIRED: expiry job
    COMMITTED --> RELEASED: cancellation (sale reversed)
    RELEASED --> [*]
    EXPIRED --> [*]
```

### 6.1 Create

1. Validate/normalize reference (`<= 64` chars), reference type `CHECKOUT|ORDER`, non-empty items, quantity `1..10000`.
2. If the reference exists: return `COMMITTED` or unexpired `ACTIVE` as-is (idempotent retry); otherwise `409 RESERVATION_NOT_ACTIVE` because an expired/released reference is not reusable.
3. Release up to 100 overdue reservations as a housekeeping step.
4. Expiry = request `expiresAt` or `now + reservationTtl`; must be in the future.
5. Insert header `ACTIVE`, then per item:
   - **Quantity:** lock all matching stock rows (`FOR UPDATE`), validate aggregate free stock, then distribute the quantity across rows. Each update uses `reserved_quantity + take <= on_hand_quantity`; each allocation writes a `RESERVED` movement. Allocation order is warehouse id, deterministic.
   - **Serialized:** lock eligible `AVAILABLE` devices (`ORDER BY created_at, id LIMIT n FOR UPDATE`), update each to `RESERVED` with the reservation id, insert one line per unit, write a `RESERVED` device movement.
6. Any failure rolls back the transaction, including partial reservations.

### 6.2 Commit

- Locks the reservation header (`FOR UPDATE`); `COMMITTED` returns current state (idempotent); non-`ACTIVE` returns `409`.
- Quantity: reduce `on_hand_quantity` and `reserved_quantity` by the line quantity; write `SALE` with both deltas negative.
- Serialized: `RESERVED -> SOLD` where `reserved_by_reservation_id` matches; write `SOLD` device movement. `reserved_by_reservation_id` is retained.
- Sets `COMMITTED`, `committed_at`.

### 6.3 Release

- Locks the header; `RELEASED`/`EXPIRED` returns current state. For an expiry release, the locked status must still be `ACTIVE`; a reservation committed concurrently is not reversed. Otherwise it processes lines.
- **ACTIVE quantity:** reduce `reserved_quantity`; movement `RESERVATION_RELEASED`.
- **COMMITTED quantity:** increase `on_hand_quantity`; movement `RETURNED`.
- **ACTIVE serialized:** `RESERVED -> AVAILABLE`, clear reservation linkage.
- **COMMITTED serialized:** `SOLD -> AVAILABLE`, clear linkage.
- Sets `RELEASED` (manual) or `EXPIRED` (job) with `released_at`/`release_reason`.

### 6.4 Expiry

`ReservationExpiryJob` runs with fixed delay and initial delay `revocart.inventory.reservation-expiry-scan-ms` (default `60000`), selecting up to 100 `ACTIVE` rows with `expires_at <= NOW()` and releasing each as `EXPIRED`. `reserve()` also performs the same sweep opportunistically.

### 6.5 Concurrency and failure semantics

- Quantity and serialized allocation use `SELECT ... FOR UPDATE` plus guarded updates; a concurrent change yields `409 RESERVATION_CONFLICT` and full rollback.
- Commit/release are idempotent by state; mismatched stock yields `409 RESERVATION_STOCK_MISMATCH`.
- M05 releases the reservation if M06 order creation throws. M06's order transaction and the M04 call are not atomic; a remote success followed by local rollback can leave stock committed for an order that was not persisted (documented consistency gap, OD-13).
- Late payment after release/expiry: commit returns `409`, and M06's transaction fails; no re-reservation rule is invented.

---

## 7. Checkout and Order Integration

### 7.1 Checkout (M05)

1. Load cart; reject empty (`400 CART_EMPTY`).
2. For each cart line, read catalog product via internal API and require `ACTIVE`; price comes from catalog.
3. Compute subtotal/shipping/total.
4. Generate `CHK-yyyyMMdd-<12 hex>` reservation reference.
5. `POST /internal/v1/inventory/reservations` with `referenceType=CHECKOUT`, customer id and line items (`catalogProductId`, `quantity`). No `storeId` is sent because store routing is not approved.
6. Create the order via M06 internal API with the same `reservationReference`.
7. On order-create failure, release the reservation (`409`-safe best effort inside the catch path) and rethrow.
8. Clear cart items and return the order.

No catalog stock decrement, compensation increment or order-cancel stock logic exists in M05.

### 7.2 Orders (M06)

- `orders.reservation_reference` is persisted at creation; request values longer than 64 chars are rejected.
- Payment confirmation: `PENDING_PAYMENT -> CONFIRMED`, then commit the M04 reservation; already-confirmed-or-later is idempotent. If commit fails, the order transaction rolls back and the order remains `PENDING_PAYMENT`.
- Buyer cancellation (`PENDING_PAYMENT`/`CONFIRMED`): release first, then set `CANCELLED` and write history.
- Admin cancellation follows the same release-first behavior; other transitions are unchanged.
- `InventoryInternalClient` replaces the deleted catalog stock client; no M06 code restores catalog stock.

### 7.3 Payment failure (documented, not decided)

- M07 marks `purchase_payments.FAILED`; the order remains `PENDING_PAYMENT`.
- No automatic cancellation/re-reservation is implemented. The active reservation expires and stock returns automatically.
- Whether the order should be cancelled immediately, retried, or given a grace window remains an open business rule.

---

## 8. Receipts, Adjustments and Transfers

### 8.1 Supplier quantity receipt

`POST /stock/receipts` requires product, positive quantity, location (default `MAIN-WH`), optional variant/SKU/unit cost/currency, supplier name and invoice reference. It:

1. Validates the location is active and the product uses the quantity model.
2. Upserts the stock item (`product + variant_key + warehouse`) and increments `on_hand_quantity` atomically; updates last cost/currency and SKU.
3. Inserts a `SUP-yyyyMMdd-...` header in `supplier_stock_receipts` and a `RECEIVED` movement whose `reference_type` is `SUPPLIER_RECEIPT` and `reference_id` is the receipt id.

Serialized supplier receipts continue through `POST /supplier-stock` (device units).

### 8.2 Customer-acquisition intake

Existing `POST /internal/v1/inventory/acquired-devices` remains idempotent by unique `selling_request_id`; it preserves source, acquisition cost, device identity/condition and location, and creates an `INTAKE_PENDING` serialized device. Approval is still required before the unit is purchasable.

### 8.3 Adjustment

`POST /stock/adjustments` applies a signed delta with reason/reference; when the reason is blank the service records `Manual stock adjustment.` so the movement remains auditable. A negative adjustment cannot take `on_hand_quantity` below `reserved_quantity`; it writes an `ADJUSTMENT` movement with actor/role and resulting balances.

### 8.4 Transfer

`POST /stock/transfers` validates active distinct locations and sufficient unreserved stock at the source (`on_hand - reserved`), moves quantity, writes the transfer document and `TRANSFER_OUT`/`TRANSFER_IN` movements. Reserved stock is not transferable. `GET` transfer history is not exposed; query via SQL/audit until an API contract is approved.

### 8.5 Serialized device move/scrap

Unchanged endpoints, with two behavioral changes:

- `POST /devices/{id}/move` rejects `RESERVED`/`SOLD` devices and writes `inventory_movements`.
- `POST /devices/{id}/scrap` rejects `RESERVED`/`SOLD` devices and no longer calls Catalog.

---

## 9. Movement Audit Model

Quantity movement types written by source: `OPENING_BALANCE`, `RECEIVED`, `ADJUSTMENT`, `RESERVED`, `SALE`, `RETURNED`, `RESERVATION_RELEASED`, `RESERVATION_EXPIRED`, `TRANSFER_OUT`, `TRANSFER_IN`.

Device movement types written by source: `RECEIVED`, `INSPECTION_RECORDED`, `QUALITY_CHECK_RECORDED`, `REFURBISHMENT_STARTED`, `REFURBISHMENT_COMPLETED`, `AVAILABILITY_APPROVED`, `DEVICE_SCRAPPED`, `LOCATION_CHANGED`, `RESERVED`, `SOLD`, `RESERVATION_RELEASED`, `RESERVATION_EXPIRED`.

Each row captures source reference, reason, actor id/role and timestamp. Tables are append-only by convention only; no database trigger prevents updates. There is no unified cross-service audit table.

---

## 10. Store-to-Location Mapping

- M08 remains the store master (`stores` table, store IDs).
- M04 `warehouses.location_type=STORE` plus `warehouses.store_id` maps one inventory location to one M08 store; the partial unique index enforces one M04 location per store.
- Mapping is explicit admin action (`POST /warehouses/{id}/store-mapping`), not automatic; no event replication from M08. A `STORE` location can be created without a mapping; a null `storeId` on the mapping call clears the current mapping.
- Availability, stock listing, low-stock and reservations accept an optional `storeId` and resolve it through this mapping.
- Checkout does not send `storeId` yet; store selection/serviceability is pending. A store without a mapped M04 location reports zero availability.

---

## 11. Low-Stock Behavior

- Effective threshold = `inventory_stock_items.low_stock_threshold` when greater than 0, otherwise `inventory_product_configs.low_stock_threshold`.
- A stock item is low when `available (on_hand - reserved) <= effective threshold`.
- Product-level threshold can be set through `PUT /stock/product-configs/{catalogProductId}`; variant/location threshold through `PUT /stock/thresholds`.
- `GET /stock/low-stock` returns the list, optionally filtered by store; `/internal/v1/inventory/stats` includes a low-stock count.
- No notification, scheduler or alert delivery is implemented; recipients/channels remain blocked by OD-03/OD-09.

---

## 12. Configuration and Security

| Property | Default | Purpose |
|---|---|---|
| `revocart.inventory.reservation-ttl` | `PT15M` | Default reservation lifetime; operational default only |
| `revocart.inventory.reservation-expiry-scan-ms` | `60000` | Expiry job fixed delay and initial delay |
| `revocart.internal.token` | local token | Internal service authentication |

- Admin endpoints: `@PreAuthorize("hasRole('ADMIN')")` and `/api/v1/admin/**` matcher.
- Public availability GET is anonymous; batch `productIds` is required by Spring (missing parameter currently returns 500 via the global catch-all).
- Internal token comparison uses `MessageDigest.isEqual` (constant-time).
- No fine-grained inventory permissions, rate limits or audit PII rules were added.
- M05/M06 service configs gained `revocart.services.inventory-url` (`REVOCART_INVENTORY_URL`, default `http://localhost:8084`) and `revocart.internal.token` (`REVOCART_INTERNAL_TOKEN`, default local token) aligned with M04.

---

## 13. Source File Index

### Inventory (M04)

- `db/migration/V3__inventory_authority_and_reservations.sql`
- `service/InventoryStockService.java`
- `service/InventoryService.java` (catalog sync removed, location/store mapping, device guards, stats)
- `controller/AdminInventoryController.java`
- `controller/InternalInventoryController.java`
- `controller/InventoryAvailabilityController.java`
- `config/ReservationExpiryJob.java`
- `InventoryRefurbServiceApplication.java` (`@EnableScheduling`)
- `src/main/resources/application.yml`
- `src/test/java/.../InventoryApiSecurityTest.java` (mock/response update; not executed)

### Catalog (M03)

- `db/migration/V3__remove_catalog_stock_authority.sql`
- `service/CatalogService.java`
- `controller/InternalCatalogController.java`
- related DTO/record changes

### Checkout (M05)

- `service/CartCheckoutService.java` (cart CRUD, availability validation, checkout preview/order orchestration)
- `client/InventoryInternalClient.java`
- `client/CatalogInternalClient.java` (stock adjustment removed)
- `src/main/resources/application.yml`

### Orders (M06)

- `db/migration/V3__order_inventory_reservations.sql`
- `service/OrderService.java`
- `client/InventoryInternalClient.java`
- `client/CatalogInternalClient.java` (deleted)
- `src/main/resources/application.yml`

---

## 14. Verification Plan (Not Executed)

Ordered steps for a later approved execution phase:

1. `mvn -q -pl ... -am clean verify` for M03, M04, M05, M06 (or the full reactor).
2. Start PostgreSQL and let Flyway apply V3 in each database; confirm checksums and seed rows.
3. Unit/integration tests for:
   - quantity reserve/commit/release/expiry and idempotent retries;
   - serialized reserve/commit, cancellation restock and double-reserve rejection;
   - concurrent checkout reservation attempts against one stock row;
   - adjustment below reserved rejection;
   - transfer OUT/IN balance and location validation;
   - low-stock effective threshold precedence;
   - store-filtered availability via mapping;
   - M05 checkout success and order-create failure release;
   - M06 payment commit, buyer/admin cancel release, late payment conflict.
4. API smoke through the gateway with ADMIN/BUYER tokens and internal-token calls.
5. Verify the expiry job releases an abandoned reservation after TTL.
6. Confirm no catalog endpoint or schema column still exposes stock.

Until then, this plan is `IMPLEMENTED` at source level and `NOT VERIFIED` at runtime.

---

## 15. Remaining Open/Configurable Details

1. Business reservation TTL (current `PT15M` is operational only).
2. Payment failure/late payment: cancel vs retry vs grace window; success-after-expiry behavior.
3. Checkout store routing/serviceability/pincode rules.
4. Transfer approval/authorization and partial/multi-line transfer documents.
5. Low-stock recipients/channels and alert throttling (OD-03).
6. Supplier master/PO/payment/reconciliation depth (OD-09).
7. Non-seed stock backfill and reconciliation tooling.
8. Outbox/idempotency/timeout policy for M04↔M05/M06 calls (OD-13).
9. Fine-grained inventory permissions (OD-05) and audit/PII retention.
10. Runtime verification evidence for every item above (`NOT VERIFIED`).
