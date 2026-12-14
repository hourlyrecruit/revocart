# 03 — Data Ownership, Events & Distributed Workflows

**Document Status:** Planned Baseline — Pending Architectural Review & Approval  
**Project Phase:** Planning → Technical Documentation → Architecture Review → Approval → Implementation  
**Source Specification:** `RevoCart_Backend_Architecture_Technical_Specification.md`

---

## 1. Data Ownership & PostgreSQL Isolation

### 1.1 Database-per-Module / Service Rules

Every module (and every sub-service boundary inside a multi-service module) is the **sole writer and authoritative owner** of its data:

1. **No Cross-Service Table Access:** Module A must never run `SELECT`, `INSERT`, `UPDATE`, or `DELETE` against Module B's tables.
2. **No Cross-Service Foreign Keys:** References to entities owned by another module (e.g., `buyerId`, `partnerId`, `productId`, `orderId`, `storeId`) are stored as opaque UUID/scalar identifiers without SQL `FOREIGN KEY` constraints across boundaries.
3. **No Shared JPA Entities:** Never place `@Entity` classes or Spring Data `Repository` interfaces in shared libraries.
4. **RDS Topology (`PROPOSED — REQUIRES APPROVAL`):** Initially, a single Amazon RDS for PostgreSQL cluster may host isolated databases (or isolated schemas with dedicated per-module database roles/credentials). High-load modules (e.g., M04 Inventory, M06 Orders, M07 Payments) can migrate to separate RDS instances later without code changes.
5. **Logical Sub-Domain Schema Separation:** Inside multi-service modules (M02, M03, M04, M05, M06, M08, M09), each reconciled sub-service owns distinct schema/table prefixes (e.g., `partner_*` vs. `procurement_*`) with zero cross-table FKs so future extraction into standalone microservices requires only database split + HTTP/Kafka client swap.

### 1.2 Flyway Migration Standards

- Each module owns and executes its own Flyway migrations (`classpath:db/migration`).
- Versioned naming (`PROPOSED — REQUIRES APPROVAL`): `V{N}__{short_description}.sql` (e.g., `V1__init_identity_schema.sql`).
- Never write a global migration spanning multiple module databases.
- **Rolling-Deployment Compatibility:** Migrations must be backward-compatible with the currently running application version during rolling ECS deployments (expand-and-contract pattern for column drops/renames).
- Every module using Kafka Outbox must include its `outbox_events` table (and `processed_events` table where consuming events) in its Flyway migrations.

---

## 2. Kafka Event-Driven Architecture

### 2.1 Synchronous REST vs. Asynchronous Kafka

- **Use REST** when the caller requires immediate validation or synchronous response (e.g., cart price calculation, stock reservation check at checkout, store lookup).
- **Use Kafka** when work is asynchronous, multiple modules react to a business fact, or workflows need decoupling and retry resilience (e.g., `OrderPlaced`, `QualityCheckPassed`, `PaymentCaptured`).
- **Rule:** Publish meaningful business facts, not fine-grained CRUD/method chatter.

### 2.2 Standard Event Envelope (`PROPOSED — REQUIRES APPROVAL`)

Every Kafka message must conform to this JSON envelope (aligned with Section 7.3 of the architecture spec):

```json
{
  "eventId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "eventType": "OrderPlaced",
  "eventVersion": "1.0",
  "occurredAt": "2026-12-14T11:20:00Z",
  "producer": "revocart-order-service",
  "correlationId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "aggregateId": "ord_01J...",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "payload": {
    "orderId": "01J...",
    "buyerId": "01J...",
    "totalAmount": 24999.00,
    "currency": "INR"
  }
}
```

**PII Restriction Rule:** Never embed raw KYC documents, Aadhaar/PAN values, passwords, tokens, raw card details, or unnecessary personal data in Kafka payloads. Pass entity IDs and minimal business facts; authorized consumers query the owning service if extra details are required.

### 2.3 Reliability Patterns (Mandatory)

1. **Transactional Outbox Pattern:**
   - Business state mutation and insertion into `outbox_events` happen inside the **same local PostgreSQL transaction** (`@Transactional`).
   - An outbox relay/poller (or CDC — `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`: scheduled Spring outbox publisher vs. Debezium CDC) publishes unpublished outbox rows to Kafka and marks them published.
2. **Idempotent Consumers:**
   - Consumers record `eventId` in a local `processed_events` table within the consumer's `@Transactional` boundary (unique PK on `event_id` + `consumer_group`). Duplicate deliveries are acknowledged and safely skipped.
3. **Retry, Backoff & Dead-Letter Queue (DLQ):**
   - Topic naming (`PROPOSED — REQUIRES APPROVAL`): `revocart.<domain>.<event-name>.v1` and DLQ `revocart.<domain>.<event-name>.v1.dlq`.
   - Partition key: `aggregateId` (ensures per-aggregate ordering where required, e.g., all events for one `orderId` or `deviceId`).
   - Transient failures use bounded exponential backoff retries before routing to `.dlq` with alerting.
4. **Schema Evolution:**
   - Additive optional fields stay backward-compatible within `v1`. Breaking changes require a new `eventVersion` or versioned topic and consumer-first rollout.

---

## 3. Master Domain Event Catalog (`PROPOSED — REQUIRES APPROVAL`)

*Reconciles all illustrative events in Section 7.2 of the architecture spec into module producers and consumers.*

| Event Type | Topic (`PROPOSED`) | Producer Module | Consumer Modules | Partition Key |
|---|---|---|---|---|
| `UserAccountStatusChanged` | `revocart.identity.account-status.v1` | M01 Identity | M02, M08, M09 | `userId` |
| `PartnerApproved` / `PartnerSuspended` | `revocart.partner.status.v1` | M02 Partner & Procurement | M02 (Procurement), M09, M10 | `partnerId` |
| `SupplySubmissionAccepted` | `revocart.partner.supply-accepted.v1` | M02 Partner & Procurement | M04 Inventory, M09 | `submissionId` |
| `PurchaseOrderCreated` / `GoodsReceived` | `revocart.procurement.po.v1` | M02 Partner & Procurement | M04 Inventory, M09, M10 | `purchaseOrderId` |
| `DeviceIntakeCompleted` | `revocart.refurbishment.intake.v1` | M04 Inventory & Refurb | M04 (Inventory), M10 | `deviceUnitId` |
| `RefurbishmentCompleted` | `revocart.refurbishment.completed.v1` | M04 Inventory & Refurb | M04 (Inventory), M10 | `deviceUnitId` |
| `QualityCheckPassed` / `QualityCheckRejected` | `revocart.refurbishment.quality.v1` | M04 Inventory & Refurb | M04 (Inventory), M03 Catalog, M10 | `deviceUnitId` |
| `InventoryReceived` / `StockAvailabilityChanged` | `revocart.inventory.stock.v1` | M04 Inventory & Refurb | M03 Catalog & Search, M10 | `productId` |
| `InventoryReserved` / `InventoryReleased` | `revocart.inventory.reservation.v1` | M04 Inventory & Refurb | M05 Checkout, M06 Orders | `reservationId` |
| `ProductPublished` / `ProductUnpublished` | `revocart.catalog.product.v1` | M03 Catalog & Search | M03 (Search), M05 Pricing, M09, M10 | `productId` |
| `PriceOrPromotionChanged` | `revocart.pricing.updated.v1` | M05 Pricing & Checkout | M03 (Search), M10 | `productId` |
| `OrderPlaced` | `revocart.orders.placed.v1` | M06 Orders & Fulfillment | M07 Payment, M04 Inventory, M09, M10 | `orderId` |
| `OrderCancelled` / `ReturnRequested` | `revocart.orders.lifecycle.v1` | M06 Orders & Fulfillment | M04 Inventory, M07 Payment, M06 (Fulfillment), M09, M10 | `orderId` |
| `PaymentAuthorized` / `PaymentCaptured` / `PaymentFailed` | `revocart.payment.status.v1` | M07 Payment | M06 Orders, M09, M10 | `orderId` |
| `RefundCompleted` / `PartnerPayoutRecorded` | `revocart.payment.settlement.v1` | M07 Payment | M06 Orders, M02 Procurement, M09, M10 | `paymentId` |
| `ShipmentCreated` / `DeliveryStatusUpdated` | `revocart.fulfillment.shipment.v1` | M06 Orders & Fulfillment | M06 (Orders), M09, M10 | `orderId` |
| `RepairBooked` / `RepairStatusChanged` | `revocart.repair.lifecycle.v1` | M08 Repair, Store & Workforce | M08 (Workforce), M09, M10 | `repairJobId` |
| `TechnicianAssigned` | `revocart.workforce.assignment.v1` | M08 Repair, Store & Workforce | M08 (Repair), M09 | `assignmentId` |
| `SupportTicketCreated` / `SupportTicketEscalated` | `revocart.support.ticket.v1` | M09 Support & Notification | M09 (Notification), M10 | `ticketId` |

---

## 4. Distributed Workflows & Saga Specifications

### 4.1 Workflow A: Cart, Checkout, Order & Payment Saga (`PROPOSED — REQUIRES APPROVAL`)

* **Initiating Service & Command:** M05 (`POST /api/v1/checkout/confirm` with `Idempotency-Key`).
* **State Owners:** M05 (Checkout Session), M04 (Inventory Reservation), M06 (Order State), M07 (Payment Transaction).

```mermaid
sequenceDiagram
    actor Buyer
    participant M05 as M05 Checkout & Pricing
    participant M03 as M03 Catalog
    participant M04 as M04 Inventory
    participant M06 as M06 Order Management
    participant M07 as M07 Payment (Razorpay)
    participant M09 as M09 Notification

    Buyer->>M05: POST /api/v1/checkout/confirm (Idempotency-Key)
    M05->>M03: Validate sellable product status (NEW/REFURBISHED)
    M05->>M05: Evaluate retail prices, taxes & coupon lock
    M05->>M04: POST /internal/v1/inventory/reservations (TTL lock)
    M04-->>M05: Reservation CONFIRMED (reservationId, expiresAt)
    M05->>M06: POST /internal/v1/orders (Order PENDING_PAYMENT + price snapshot)
    M06-->>M05: orderId created
    M05->>M07: POST /internal/v1/payments/intents (orderId, amount, Idempotency-Key)
    M07-->>M05: paymentIntentId + Razorpay order reference
    M05-->>Buyer: Checkout confirmed -> Proceed to Razorpay UI

    Note over M07: Razorpay Webhook (Signature Verified)
    M07->>M07: Mark Payment CAPTURED
    M07->>M06: Kafka PaymentCaptured
    M06->>M06: Order -> CONFIRMED (trigger fulfillment)
    M06->>M04: Confirm/Commit inventory deduction
    M06->>M09: Trigger order confirmation notification
```

* **Failure, Timeout & Compensation:**
  1. **Reservation Failure / Out of Stock:** Checkout fails immediately with `409 Conflict`; no order created.
  2. **Payment Timeout / Uncertain Gateway Outcome:** M07 **must not** treat a network timeout as failed; M07 runs active reconciliation against Razorpay status API (`OPEN DECISION` on exact timeout threshold, e.g., 15–30 min reservation TTL).
  3. **Confirmed Payment Failure / Reservation Expiry:** M07 emits `PaymentFailed` -> M06 marks Order `CANCELLED` -> M04 releases reservation (`RESERVED` -> `SELLABLE`) -> M05 unlocks coupon if held.
  4. **Duplicate Webhook / Retry:** Handled via `Idempotency-Key` and M07 gateway event deduplication.
  5. **Manual Intervention:** Admin reconciliation queue for payment captured after reservation expiry (either allocate alternate stock or trigger automated refund).

---

### 4.2 Workflow B: Partner Supply, Procurement, Refurbishment & Resale Workflow

* **Initiating Service & Command:** M02 (`POST /api/v1/partner/supply-submissions`).
* **State Owners:** M02 (Partner/KYC/Procurement PO), M04 (Intake/Refurbishment/Quality/Inventory), M03 (Catalog/Search), M05 (Retail Pricing).

```mermaid
flowchart LR
    S1["1. Partner KYC Approved (M02)"] --> S2["2. Partner Supply Submission (M02)"]
    S2 --> S3["3. Procurement Review & PO Issued (M02)"]
    S3 --> S4["4. Physical Goods Receipt (M02 + M04)"]
    S4 -->|"NEW Device"| S5["5a. Authenticity & Warranty Check (M04)"]
    S4 -->|"USED Intake"| S6["5b. Intake, Wipe, Refurbish & QC (M04)"]
    S5 -->|"Passed"| S7["6. Stock marked SELLABLE (M04)"]
    S6 -->|"QualityCheckPassed -> REFURBISHED"| S7
    S7 --> S8["7. Catalog Published (M03) & Retail Price Set (M05)"]
    S8 --> S9["8. RevoCart Sells to Buyer (M05/M06/M07)"]
    S3 -.->|"Separate Financial Track"| S10["Partner Payable / Settlement (M02 + M07)"]
```

* **Critical Guardrails:**
  * `USED` devices **cannot** transition to `SELLABLE` or be published in M03 Catalog until M04 Refurbishment records data-wipe confirmation (where applicable), grading, and `QualityCheckPassed`.
  * Partner supply cost in M02 never exposes or dictates buyer-facing retail price in M05.
  * Partner payout in M07 is strictly decoupled from buyer order payment collection.

---

### 4.3 Workflow C: Repair Booking, Diagnosis, Estimate Approval & Completion

* **Initiating Service & Command:** M08 (`POST /api/v1/repairs`).
* **State Owners:** M08 (Repair Job, Store Location, Workforce Assignment), M04 (Optional spare parts stock), M07 (Repair payment if online), M09 (Customer updates).

1. Buyer books repair at a RevoCart Store (validated via M08 Store & Location) or pickup slot.
2. M08 validates service availability and publishes `RepairBooked`.
3. Store/Warehouse staff receive device and record intake condition.
4. M08 Workforce Management assigns an available, skill-matched RevoCart Technician (`TechnicianAssigned`).
5. Technician records diagnosis + itemized repair estimate -> M09 notifies Buyer.
6. Buyer approves (`POST /api/v1/repairs/{id}/estimate/approve`) or rejects estimate.
   - If **rejected**: device moves to `RETURN_PENDING` (diagnostic fee rules `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`).
   - If **approved**: Technician executes repair, records spare parts used (reserved/deducted via M04 Inventory if tracked), and submits for QC.
7. Authorized RevoCart Quality Staff verify repair -> Payment collected (M07) -> Device handed over/delivered (M06) -> `RepairStatusChanged` (`COMPLETED`).

---

### 4.4 Workflow D: Order Cancellation, Return, Exchange & Refund Saga

* **Initiating Service & Command:** M06 (`POST /api/v1/orders/{id}/cancel` or `POST /api/v1/orders/{id}/returns`).
* **Compensation & Recovery:**
  1. **Pre-Shipment Cancel:** M06 validates cancellable state -> emits `OrderCancelled` -> M04 releases/restocks inventory -> M07 initiates Razorpay refund (`Idempotency-Key`) -> M06 cancels shipment request if pending.
  2. **Post-Delivery Return/Exchange:** M06 creates Return/Exchange request (`OPEN DECISION` on return eligibility window & inspection rules) -> M06 Fulfillment creates reverse pickup shipment -> M04 inspects returned device (`SELLABLE` vs. `INSPECTION`/`DAMAGED`) -> M07 triggers refund (for return) or M06 creates replacement fulfillment (for exchange).
  3. **Failure Handling:** If Razorpay refund times out, M07 retries with idempotency key and reconciles gateway refund status before alerting operations.
