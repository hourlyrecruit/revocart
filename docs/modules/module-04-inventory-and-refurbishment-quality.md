# Module 04 - Inventory & Refurbishment Quality

**Service:** `services/revocart-inventory-refurb-service` (`revocart-inventory-refurb-service`, port `8084`)
**Database:** `revocart_inventory_refurb`
**Status:** `PARTIALLY IMPLEMENTED` — device intake/inspection/quality/refurbishment/approval/movement plus authoritative quantity stock, store-to-location mapping, reservations/expiry, quantity transfers and low-stock queries are implemented at source level. The OD-08 module is now layered with JPA entities (`entity`), Spring Data JPA repositories (`repository`), explicit mappers (`mapper`), top-level request/response DTOs (`dto/request`, `dto/response`), service interfaces plus implementations (`service`, `service/impl`), controllers, and Flyway V2/V3/V4 constraints. Supplier master/POs/payments/reconciliation, transfer approvals and low-stock notification delivery remain `PLANNED`/open.
**Verification:** OD-08 layered source implementation reviewed statically 2026-12-16; execution/build/tests/migrations **`NOT VERIFIED`** in this pass.
**Authority:** M04 is the single source of truth for stock and availability (OD-08 approved direction, architecture `01` §7.1).

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Inventory ERD](../architecture/05-service-erds.md#3-m04-inventory--revocart_inventory_refurb) · [Supplier Intake Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#3-supplier-stock-intake-inspection-quality-approval-and-catalog-availability) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md) · [M04 Plan](../implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md)

---

## 1. Responsibilities

- Authoritative owner of RevoCart physical inventory: inventory locations, supplier quantity/unit receipts, individual device records, quantity stock, inspection, quality checks, refurbishment tasks, availability approval, scrap, moves/transfers, reservations and append-only-by-convention movement history (`IMPLEMENTED` source).
- Supports two inventory models without forcing every product into serialized devices:
  - `SERIALIZED` — individual units in `inventory_devices` with IMEI/serial and lifecycle status.
  - `QUANTITY` — aggregate stock in `inventory_stock_items` with on-hand/reserved counts, variant key and location.
- Physical intake of completed customer-acquired devices from operations service (`POST /internal/v1/inventory/acquired-devices`, idempotent by unique `selling_request_id`) (`IMPLEMENTED`).
- Store ownership stays in M08. M04 owns inventory locations (`warehouses`) and an explicit logical mapping `warehouses.store_id`; M04 never queries the M08 database.
- Availability gating so devices become customer-purchasable only after required inspection/quality/refurbishment/catalog link/admin approval (`IMPLEMENTED`).
- Public/internal availability lookup for catalog/checkout integration, now covering serialized + quantity stock and optional store filter. Checkout uses M04 reservations (`IMPLEMENTED` source; runtime `NOT VERIFIED`).
- Suppliers are external/offline: `External Supplier -> RevoCart Team -> Physical Product Receipt -> Admin Inventory Entry -> Quality Approval -> Product Availability`. No supplier account/portal or procurement app exists; supplier master data, purchase orders, supplier payments and reconciliation are **not implemented** (`PLANNED`, OD-09).

---

## 2. Serialized Device Lifecycle (`InventoryStatus`)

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
    AVAILABLE --> RESERVED
    RESERVED --> SOLD
    RESERVED --> AVAILABLE
    SOLD --> AVAILABLE
    AVAILABLE --> SCRAPPED
    SCRAPPED --> [*]
```

Approval (`AVAILABLE`) requires:

- quality status `PASSED` (aggregate of recorded quality checks; any FAIL yields `FAILED`),
- refurbishment status `COMPLETED` or `NOT_REQUIRED`,
- valid linked catalog product (`catalog_product_id` or resolvable unique `sku` via catalog internal API) with allowed non-`USED` product type (catalog DB itself allows only NEW/REFURBISHED),
- device not scrapped/failed/scrap-grade.

Approval **does not** touch Catalog stock. Catalog stock authority and its internal adjustment endpoint were removed; availability is derived by M04 from device/quantity state. `RESERVED` and `SOLD` devices cannot be scrapped or moved; release/commit is controlled by the reservation lifecycle in Section 5.

---

## 3. Implemented APIs

### Admin (`/api/v1/admin/inventory`, `@PreAuthorize("hasRole('ADMIN')")`; `BUYER` denied 403)
- `GET /devices`, `GET /devices/{id}`, `GET /stats` — device list/detail/stats.
- `POST /supplier-stock` — record external supplier receipt and individual device units.
- `POST /devices/{id}/inspection`, `POST /devices/{id}/quality-checks`.
- `POST /devices/{id}/refurbishment/start`, `POST /devices/{id}/refurbishment/complete`.
- `POST /devices/{id}/approve` — final availability approval (`AVAILABLE`; no catalog stock sync).
- `POST /devices/{id}/scrap` — scrap device (reserved/sold units rejected).
- `POST /devices/{id}/move` — warehouse move with movement history.
- `GET /warehouses`, `POST /warehouses` — list/create inventory locations. A `STORE` location can be created without a store mapping and mapped later. `POST /warehouses/{id}/store-mapping` maps a `STORE` location to an M08 `storeId`; a null `storeId` clears the mapping.
- `GET /stock` — quantity stock by product/warehouse/store; includes on-hand, reserved, available and effective low-stock threshold.
- `GET /stock/low-stock` — items at or below the effective threshold.
- `POST /stock/receipts` — quantity supplier receipt (supplier name, invoice, product/variant/SKU, quantity, unit cost, currency, location).
- `POST /stock/adjustments` — auditable manual adjustment with reason/reference; cannot go below reserved quantity.
- `POST /stock/transfers` — immediate Admin quantity transfer between inventory locations, with `TRANSFER_OUT`/`TRANSFER_IN` movements and a transfer document.
- `PUT /stock/thresholds` — per product/variant/location low-stock threshold.
- `GET|PUT /stock/product-configs/{catalogProductId}` — inventory model (`SERIALIZED`/`QUANTITY`) and product-level threshold.

### Public (`/api/v1/inventory/availability`)
- `GET /{catalogProductId}` — availability across both models, optional `storeId`.
- `GET ?productIds=...` — batch availability, optional `storeId`. Missing `productIds` is caught by the global catch-all handler and currently returns 500 (existing framework-error mapping gap tracked as API-06, not changed here).

### Internal (`/internal/v1/inventory`, `X-Internal-Token` constant-time)
- `GET /stats` — stats for reporting (includes quantity on-hand/reserved/available and low-stock count).
- `GET /availability/{catalogProductId}` — authoritative availability for checkout/catalog.
- `GET /stock` — quantity stock lookup.
- `POST /reservations` — idempotent-by-reference reservation create.
- `GET /reservations/{reservationReference}`.
- `POST /reservations/{reservationReference}/commit` — sale commit (idempotent).
- `POST /reservations/{reservationReference}/release` — release/restore.
- `POST /acquired-devices` — idempotent intake from operations when selling request reaches `COMPLETED`.
- `GET /acquired-devices/{sellingRequestId}` — lookup intake record.

---

## 4. Data Model (V2 + V3 + V4)

**V2 `inventory_management.sql` (6 tables):**
- `warehouses` (seeded `MAIN-WH`; code unique, address, active)
- `supplier_stock_receipts` (unique `receipt_reference`, supplier/invoice, warehouse, receiver, units)
- `inventory_devices` (serialized units; source, identity, IMEI/serial uniqueness, condition, quality/refurbishment/status, warehouse, cost, version)
- `inventory_quality_checks`, `inventory_refurbishment_tasks`
- `inventory_movements` (device lifecycle/location history)

**V3 `inventory_authority_and_reservations.sql` (6 new tables + device/location changes):**
- `warehouses.location_type` (`WAREHOUSE`/`STORE`) and `store_id` with a unique partial index (one M04 location per M08 store).
- `inventory_product_configs` — `catalog_product_id` PK, `inventory_model`, product-level low-stock threshold.
- `inventory_stock_items` — product + `variant_key` + warehouse unique; `on_hand_quantity`, `reserved_quantity`, SKU, location threshold, last unit cost/currency, version; checks prevent negative counts and reserved > on-hand.
- `inventory_stock_movements` — stock item, movement type, quantity/reserved deltas, after values, reference type/id, reason, actor/role, timestamp.
- `inventory_stock_transfers` — transfer reference, product/variant, from/to location, quantity, status, note, actor.
- `inventory_reservations` — unique reference, `CHECKOUT`/`ORDER` type, reference/customer, status (`ACTIVE`/`COMMITTED`/`RELEASED`/`EXPIRED`), expiry/commit/release fields.
- `inventory_reservation_items` — `SERIALIZED` line (one device) or `QUANTITY` line (stock item + quantity), with a DB check enforcing the target shape.
- Device statuses extended with `RESERVED`/`SOLD`; `reserved_by_reservation_id` and `reserved_at` added.
- Baseline: 8 catalog products configured `QUANTITY`; seed quantities imported at `MAIN-WH` with `OPENING_BALANCE` movements.

**V4 `inventory_integrity_constraints.sql` (constraints/indexes only, no new tables):**
- `chk_inventory_devices_reservation_link` enforces that `RESERVED` devices carry both `reserved_by_reservation_id` and `reserved_at`, `SOLD` devices keep a consistent optional link, and other statuses carry neither.
- Indexes for serialized reservation scans `(catalog_product_id, status, created_at, id)`, store-scoped device counts `(warehouse_id, status)`, available quantity reservation lookup `(catalog_product_id, variant_key)` partial, reservation lines by stock item, and stock movement reference IDs.

**Layered implementation:** `entity` maps all 12 tables; `repository` provides locking/search/count/sum/upsert queries; `mapper` holds explicit entity-to-DTO mapping; `service/impl/InventoryServiceImpl` and `service/impl/InventoryStockServiceImpl` implement the service interfaces; controllers bind top-level DTOs with Bean Validation on request bodies. Reservation expiry re-checks the locked header status before releasing so a concurrent commit is not reversed.

Movement types written by source: `OPENING_BALANCE`, `RECEIVED`, `ADJUSTMENT`, `RESERVED`, `SALE`, `RETURNED`, `RESERVATION_RELEASED`, `RESERVATION_EXPIRED`, `TRANSFER_OUT`, `TRANSFER_IN` (plus device lifecycle types such as `RESERVED`, `SOLD`, `RESERVATION_RELEASED`, `RESERVATION_EXPIRED`).

Details: [Inventory ERD](../architecture/05-service-erds.md#3-m04-inventory--revocart_inventory_refurb).

---

## 5. Reservation Lifecycle

Implemented source behavior; exact business TTL/payment-failure rules remain pending (architecture `01` §7.1).

| Event | Behavior |
|---|---|
| Checkout | M05 requests a reservation with a unique reference, `CHECKOUT` type, optional store and optional expiry. M04 validates availability and locks stock rows/units (`FOR UPDATE`) before reserving. |
| Order creation | M06 stores `reservation_reference` on `orders`; stock stays reserved and the reservation remains `ACTIVE`. |
| Payment confirmed | M06 calls commit. Quantity stock reduces on-hand and reserved; serialized devices become `SOLD`. Commit is idempotent. |
| Payment failed | M07 marks `purchase_payments.FAILED`; order remains `PENDING_PAYMENT`. No automatic cancellation/re-reservation is implemented because the business rule is not approved. The expiry job eventually releases stock. |
| Order/checkout failure | M05 releases the reservation when order creation fails. |
| Buyer/admin cancellation | M06 releases. `ACTIVE` reservations return held stock; `COMMITTED` reservations are reversed (`RETURNED` quantity / device back to `AVAILABLE`). |
| Timeout | Scheduled `ReservationExpiryJob` releases `ACTIVE` reservations past `expires_at` as `EXPIRED`. The release locks the reservation header and re-checks that it is still `ACTIVE`, so an expiry sweep cannot reverse a sale committed concurrently. Default scan every 60s; TTL configurable. |

Configuration: `revocart.inventory.reservation-ttl` (ISO-8601 duration, default `PT15M`) and `revocart.inventory.reservation-expiry-scan-ms` (default `60000`). The default TTL is operational, not an approved business policy.

---

## 6. Security & Audit

- Admin endpoints `@PreAuthorize("hasRole('ADMIN')")` plus `/api/v1/admin/**` matcher; public availability GET permitted; internal token validated constant-time.
- Every mutation records actor ID/role and movement/audit fields; stock movements include movement type, quantity/reserved deltas, resulting balances, reference type/id, reason, actor and timestamp. Acquired-device intake preserves source `selling_request_id`, customer/device details and acquisition cost.
- No cross-service FK; M08 store IDs are logical references only.
- Fine-grained inventory permission codes (e.g. `INVENTORY_ADJUST`, `INVENTORY_TRANSFER`, `REFURB_INTAKE`, `REFURB_TECH`, `QUALITY_APPROVE`) exist only as legacy identity seed rows and are **not enforced** by this service (`PLANNED`, OD-05).
- `inventory_movements`/`inventory_stock_movements` are append-only by convention, not protected by a DB immutability trigger.

---

## 7. Limitations / Open Business Decisions

- **OD-08 (direction approved; runtime `NOT VERIFIED`):** authoritative stock, dual models, store mapping, reservations/expiry, quantity transfers and low-stock queries are implemented. Pending: exact business TTL, payment-failure/late-payment rules, checkout store routing/serviceability, transfer approval workflow, low-stock notification channels, non-seed stock backfill.
- **OD-09 (`OPEN BUSINESS DECISION`):** minimum supplier master data, purchase orders, supplier payments, reconciliation and approval rules for offline supplier purchasing (no supplier portal). Current implementation records receipt header (`supplier_name`, optional invoice ref) + devices or quantity lines.
- **OD-09 / quality taxonomy:** exact quality check taxonomy/checklist per device category and refurbishment task types not specified in repo.
- **OD-01/OD-02 (acquisition linkage):** completed acquisition intake depends on operations completion transaction; acquisition immutability is not enforced at DB level; upload conflict is owned by M08.
- **OD-03 / OD-12:** low-stock and other inventory alerts are query/audit only until notification channels/templates are approved.
- **OD-13 (`OPEN BUSINESS DECISION`):** idempotency/compensation for ambiguous operations->inventory and checkout->reservation calls; malformed query contract; testing/CI gaps. Remote calls still occur inside local transactions.
- Status: `PARTIALLY IMPLEMENTED`; fresh execution **`NOT VERIFIED`**.
