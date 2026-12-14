# Module 04 — Inventory & Refurbishment Quality

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 1 (Inventory Core) / Phase 2 (Refurbishment & Quality)  
**Reconciled Proposed Service(s):** #5 Inventory Service + #6 Refurbishment and Quality Service (`revocart-inventory-refurb-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 04 is the authoritative owner of physical stock, serialized device identities, reservations, and pre-owned refurbishment quality gates across two internally separated sub-domains:
1. **Inventory Sub-Domain (#5):** Stock quantities by product and location (store/warehouse), individual device/serial/IMEI tracking where applicable, stock states (`SELLABLE`, `RESERVED`, `UNAVAILABLE`, `INSPECTION`, `DAMAGED`), stock receipts, transfers, manual adjustments (audited), checkout availability checks, reservation/release with TTL, and immutable stock movement ledger.
2. **Refurbishment & Quality Sub-Domain (#6):** Pre-owned (`USED`) device intake, condition/source capture, inspection checklists & functional tests, diagnosis, refurbishment work tasks, parts usage references, data-wipe confirmation (where applicable), quality grading, warranty grade assignment, and final quality approval or rejection.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream** | **M02** Partner & Procurement | `GoodsReceived` triggers new-inventory receipt or `USED` device intake |
| **Upstream** | **M08** Store & Location / Workforce | Validates `locationId` (warehouse/store) and refurbishment/quality staff IDs |
| **Downstream** | **M03** Product Catalog & Search | `QualityCheckPassed` unlocks refurbished publication; `StockAvailabilityChanged` updates search availability |
| **Downstream** | **M05** Cart & Checkout | Synchronous stock availability check & reservation creation |
| **Downstream** | **M06** Order Management | Confirms stock deduction on `PaymentCaptured` or releases reservation on `OrderCancelled` / return |
| **Downstream** | **M08** Repair & Service | Optional spare-parts stock reservation/consumption (`OPEN DECISION`) |
| **External** | Amazon S3 (Private Bucket) | Device intake photos, inspection evidence, data-wipe certificates |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **Single Authoritative Writer for Stock:** M06 Orders and M05 Checkout must **never** directly update inventory tables; all reservations/releases flow through M04 APIs/events.
2. **Zero Duplicate Reservation of Unique Devices:** Serialized/IMEI units must never be double-reserved or double-sold under concurrent checkouts.
3. **`USED` Gate Enforcement:** A pre-owned device entering as `USED` in Refurbishment remains non-sellable (`INSPECTION` / `UNAVAILABLE`) until `QualityCheckPassed` is recorded, transitioning the unit to `REFURBISHED` + `SELLABLE`.
4. **No Retail Content or Pricing:** M04 does not own buyer-facing descriptions (M03) or retail prices (M05).

---

## 2. Domain Model & State Transitions

### 2.1 Refurbishment & Quality Workflow (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> INTAKE_RECORDED: Pre-owned USED device received
    INTAKE_RECORDED --> DATA_WIPED: Data wipe confirmed (if applicable)
    DATA_WIPED --> DIAGNOSTIC_INSPECTION: Functional checklist run
    DIAGNOSTIC_INSPECTION --> REFURBISHMENT_IN_PROGRESS: Repair/parts tasks assigned
    DIAGNOSTIC_INSPECTION --> QC_PENDING: No refurbishment needed
    REFURBISHMENT_IN_PROGRESS --> QC_PENDING: Refurb tasks completed
    QC_PENDING --> QUALITY_APPROVED: Quality staff approves + assigns grade
    QC_PENDING --> REJECTED_SCRAP_OR_RETURN: Fails QC permanently
    QUALITY_APPROVED --> [*]
```

### 2.2 Inventory Unit / Stock State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> INSPECTION: Physical receipt (NEW verification or USED intake)
    INSPECTION --> SELLABLE: NEW verified OR REFURBISHED QualityCheckPassed
    INSPECTION --> DAMAGED: Failed intake / QC rejection
    SELLABLE --> RESERVED: Checkout reservation (with TTL)
    RESERVED --> SELLABLE: Reservation expired / Order cancelled
    RESERVED --> SOLD_COMMITTED: PaymentCaptured + OrderConfirmed
    SELLABLE --> UNAVAILABLE: Warehouse transfer / admin hold
    UNAVAILABLE --> SELLABLE: Transfer completed / hold lifted
    SOLD_COMMITTED --> INSPECTION: Buyer return received for inspection
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

*Sub-domain separation: `inventory_*` and `refurb_*` tables have no cross-sub-domain SQL FKs.*

### 3.1 ER Diagram

```mermaid
erDiagram
    inventory_balances ||--o{ inventory_movements : "logs"
    inventory_units ||--o{ inventory_movements : "tracks"
    inventory_reservations ||--o{ inventory_reservation_items : "locks"

    refurb_intake_records ||--o{ refurb_inspections : "undergoes"
    refurb_intake_records ||--o{ refurb_tasks : "requires"
    refurb_intake_records ||--o| refurb_quality_approvals : "finalizes"

    inventory_balances {
        uuid id PK
        uuid product_id
        uuid location_id
        int sellable_qty
        int reserved_qty
        int inspection_qty
        int damaged_qty
        bigint version
    }
    inventory_units {
        uuid id PK
        uuid product_id
        uuid location_id
        varchar serial_or_imei UK
        varchar condition_stage
        varchar unit_status
        uuid active_reservation_id
        bigint version
    }
    refurb_intake_records {
        uuid id PK
        uuid inventory_unit_id
        uuid po_id
        varchar source_condition
        boolean data_wipe_confirmed
        varchar workflow_status
    }
```

### 3.2 Key Tables & Concurrency Controls

| Sub-Domain | Table | Key Columns & Constraints |
|---|---|---|
| **Inventory** | `inventory_balances` | `id UUID PK`, `product_id UUID NOT NULL`, `location_id UUID NOT NULL`, `sellable_qty INT >= 0`, `reserved_qty INT >= 0`, `inspection_qty INT >= 0`, `damaged_qty INT >= 0`, `version BIGINT NOT NULL`, `UNIQUE (product_id, location_id)` |
| **Inventory** | `inventory_units` | `id UUID PK`, `product_id UUID NOT NULL`, `location_id UUID NOT NULL`, `serial_or_imei VARCHAR(100) UNIQUE`, `condition_stage` (`NEW`, `USED_INTAKE`, `REFURBISHED`), `unit_status` (`INSPECTION`, `SELLABLE`, `RESERVED`, `SOLD_COMMITTED`, `DAMAGED`, `UNAVAILABLE`), `active_reservation_id UUID NULL`, `version BIGINT NOT NULL` |
| **Inventory** | `inventory_reservations` & `inventory_reservation_items` | `id UUID PK`, `checkout_id UUID`, `order_id UUID NULL`, `idempotency_key VARCHAR(100) UNIQUE`, `status` (`ACTIVE`, `COMMITTED`, `RELEASED`, `EXPIRED`), `expires_at TIMESTAMPTZ NOT NULL` |
| **Inventory** | `inventory_movements` | Immutable append-only ledger (`id`, `product_id`, `unit_id NULL`, `from_location_id`, `to_location_id`, `movement_type`, `qty_delta`, `reference_id`, `actor_staff_id`, `reason`, `created_at`). |
| **Refurb** | `refurb_intake_records` | `id UUID PK`, `inventory_unit_id UUID NOT NULL`, `po_id UUID NULL`, `source_condition VARCHAR(20) CHECK (source_condition = 'USED')`, `intake_notes`, `data_wipe_confirmed BOOLEAN`, `data_wipe_s3_key`, `workflow_status` |
| **Refurb** | `refurb_inspections` & `refurb_tasks` | Functional checklist results (`JSONB` + pass/fail), technician tasks, parts references, intake/QC S3 photo keys. |
| **Refurb** | `refurb_quality_approvals` | `id UUID PK`, `intake_id UUID UNIQUE FK`, `approved BOOLEAN`, `assigned_grade`, `warranty_grade`, `quality_staff_id UUID`, `decided_at TIMESTAMPTZ` |
| **Infra** | `outbox_events` & `processed_events` | Transactional Outbox and consumer deduplication. |

**Concurrency Rule:** Reservations use pessimistic row locking (`SELECT ... FOR UPDATE`) or optimistic locking (`@Version`) with retry to guarantee `sellable_qty >= requested_qty` and zero duplicate serial reservations.

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_inventory_tables.sql` — Balances, serialized units, reservations, movements ledger.
- `V2__init_refurbishment_tables.sql` — Intake, inspections, tasks, quality approvals.
- `V3__init_outbox_and_processed_events.sql` — Messaging reliability tables.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Caller / Permission | Idempotency | Description |
|---|---|---|---|---|
| `GET` | `/api/v1/inventory/availability` | Internal / Public (aggregated) | No | Check aggregate sellable stock for `productIds` (and optional `locationId`). |
| `POST` | `/api/v1/internal/inventory/reservations` | Internal (**M05** Checkout) | `Idempotency-Key` | Atomically reserve stock/units with expiration TTL. |
| `POST` | `/api/v1/internal/inventory/reservations/{id}/release` | Internal (**M05** / **M06**) | `Idempotency-Key` | Release reserved stock back to `SELLABLE`. |
| `POST` | `/api/v1/internal/inventory/adjustments` | Staff (`INVENTORY_ADJUST`) | `Idempotency-Key` | Audited manual stock adjustment or damage write-off. |
| `POST` | `/api/v1/internal/inventory/transfers` | Staff (`INVENTORY_TRANSFER`) | `Idempotency-Key` | Transfer stock between warehouse/store locations. |
| `POST` | `/api/v1/internal/refurbishment/intakes` | Staff (`REFURB_INTAKE`) | `Idempotency-Key` | Record pre-owned `USED` device intake and S3 photos. |
| `POST` | `/api/v1/internal/refurbishment/intakes/{id}/inspections` | Staff (`REFURB_TECH`) | No | Submit diagnostic checklist and data-wipe confirmation. |
| `POST` | `/api/v1/internal/refurbishment/intakes/{id}/quality-decision` | Staff (`QUALITY_APPROVE`) | `Idempotency-Key` | Approve (`REFURBISHED` + grade) or reject; triggers `QualityCheckPassed` via outbox. |

### 4.2 Key DTO (`PROPOSED — REQUIRES APPROVAL`)

**`CreateReservationRequest`:**
```json
{
  "checkoutId": "0193f201-...",
  "ttlSeconds": 900,
  "items": [
    { "productId": "0193f1b5-...", "quantity": 1, "preferredLocationId": null }
  ]
}
```

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `InventoryReceived` & `StockAvailabilityChanged` (`revocart.inventory.stock.v1`) -> M03 (Search index), M10.
  - `InventoryReserved` & `InventoryReleased` (`revocart.inventory.reservation.v1`) -> M05, M06.
  - `DeviceIntakeCompleted`, `RefurbishmentCompleted`, `QualityCheckPassed`, `QualityCheckRejected` (`revocart.refurbishment.*.v1`) -> M03 (Catalog gate), M10.
- **Events Consumed:**
  - `GoodsReceived` (from M02) -> Creates `INSPECTION` inventory units/balances (or `USED_INTAKE` refurbishment records).
  - `OrderCancelled` / `PaymentFailed` (from M06/M07) -> Releases `ACTIVE` reservation.
  - `PaymentCaptured` (from M07/M06) -> Commits reservation (`RESERVED` -> `SOLD_COMMITTED`).

---

## 6. Security, Expiration & Failure Recovery

- **Reservation Expiry Sweeper:** Scheduled background job inside M04 scans `ACTIVE` reservations where `expires_at < NOW()` (`PROPOSED — REQUIRES APPROVAL`), checks with M06/M07 that no active payment capture is pending (`OPEN DECISION` on grace buffer), and releases expired stock while emitting `InventoryReleased`.
- **S3 Evidence Security:** Intake photos and data-wipe certificates reside in private S3 buckets accessible only via short-lived signed URLs for authorized `QUALITY_STAFF` / `ADMIN`.
- **Auditability:** Every stock adjustment and quality override logs `actor_staff_id`, timestamp, and reason.

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Concurrent reservation threads (10 threads requesting last 1 unit) -> strictly 1 succeeds, 9 receive `409 Conflict`.
- Attempting to mark `USED` unit `SELLABLE` without `refurb_quality_approvals.approved = true` is blocked by domain invariant.
- Duplicate `Idempotency-Key` returns original `reservationId` without double-decrementing stock.
- Expired reservation sweeper safely restores `sellable_qty`.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Serialized vs. Bulk Tracking | Which product categories require mandatory IMEI/serial tracking vs. quantity-only SKU balances. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Grading & Warranty Taxonomy | Exact refurbishment grade definitions (e.g., Grade A/B/C) and corresponding warranty terms. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Reservation TTL & Grace Window | Exact checkout reservation TTL (e.g., 15 min) and payment-reconciliation grace window before expiry release. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Spare Parts Inventory | Whether repair spare parts (used by M08 Repair) are tracked in M04 Inventory or managed within M08. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Bundling & Locking | Inventory (#5) and Refurbishment (#6) bundled in M04 with separate tables and pessimistic/optimistic reservation locking. |
