# Module 06 — Order Management & Fulfillment

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 3 — Commerce  
**Reconciled Proposed Service(s):** #9 Order Management Service + #11 Fulfillment and Delivery Service (`revocart-order-fulfillment-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 06 owns post-checkout order lifecycle and physical shipment delivery across two logically separated sub-domains:
1. **Order Management Sub-Domain (#9):** Order creation with immutable line-item & pricing snapshots, order status lifecycle, buyer/admin cancellation workflow, return & exchange requests, buyer order history/summaries, order audit trail, and Saga orchestration with Payment, Inventory, and Fulfillment.
2. **Fulfillment and Delivery Sub-Domain (#11):** Outbound shipment and pickup creation, courier/logistics provider integration, shipping label generation, carrier tracking events, delivery status progression, failed-attempt/exception handling, and reverse-pickup shipments for returns/exchanges.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream** | **M05** Cart & Checkout | Creates initial `PENDING_PAYMENT` order during checkout confirm |
| **Peer (Saga)** | **M04** Inventory | Receives stock commitment/release signals on order confirmation, cancellation, or return inspection |
| **Peer (Saga)** | **M07** Payment | Listens for `PaymentAuthorized`/`PaymentCaptured`/`PaymentFailed`/`RefundCompleted`; triggers refund requests on cancellation/return |
| **Downstream (Async)** | **M09** Notification & **M10** Analytics | Order confirmation, shipment tracking, delivery notifications, and sales reporting |
| **External** | Courier / Logistics Provider (`OPEN DECISION`) | AWB/label creation, pickup scheduling, inbound tracking webhooks |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **No Payment State Ownership:** **M07 Payment** owns transaction state, Razorpay webhooks, and refund execution; M06 stores only high-level payment reference/status sync.
2. **No Inventory Table Access:** M06 must never mutate M04 inventory tables directly; stock release/commit happens via API/events.
3. **Sub-Domain Boundary:** Order Management owns order lifecycle; Fulfillment owns shipment & carrier lifecycle.

---

## 2. Domain Model & State Transitions

### 2.1 Order Lifecycle State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: Order created by Checkout
    PENDING_PAYMENT --> CONFIRMED: PaymentCaptured received
    PENDING_PAYMENT --> CANCELLED: PaymentFailed or Reservation expired
    CONFIRMED --> PROCESSING_FULFILLMENT: Shipment requested
    CONFIRMED --> CANCELLED: Pre-shipment cancellation approved
    PROCESSING_FULFILLMENT --> SHIPPED: Carrier picked up / dispatched
    SHIPPED --> DELIVERED: Carrier delivered
    DELIVERED --> RETURN_REQUESTED: Buyer initiates return/exchange
    RETURN_REQUESTED --> RETURN_APPROVED: Eligibility validated
    RETURN_APPROVED --> RETURN_COMPLETED: Reverse pickup + QC + Refund/Exchange done
```

### 2.2 Shipment State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> CREATED: Shipment record initialized
    CREATED --> LABEL_GENERATED: Carrier AWB & label issued
    LABEL_GENERATED --> PICKUP_SCHEDULED: Courier pickup booked
    PICKUP_SCHEDULED --> IN_TRANSIT: Carrier scan picked up
    IN_TRANSIT --> OUT_FOR_DELIVERY: Last-mile hub scan
    OUT_FOR_DELIVERY --> DELIVERED: Proof of delivery recorded
    OUT_FOR_DELIVERY --> DELIVERY_EXCEPTION: Failed attempt / NDR
    DELIVERY_EXCEPTION --> OUT_FOR_DELIVERY: Re-attempt scheduled
    DELIVERY_EXCEPTION --> RTO_INITIATED: Return to origin
    CREATED --> CANCELLED: Order cancelled prior to dispatch
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

*Sub-domain separation: `orders_*` and `fulfillment_*` tables have zero cross-sub-domain SQL foreign keys.*

### 3.1 ER Diagram

```mermaid
erDiagram
    orders ||--o{ order_items : "contains"
    orders ||--o{ order_status_history : "audits"
    orders ||--o{ order_returns : "handles"
    order_returns ||--o{ order_return_items : "lists"

    shipments ||--o{ shipment_tracking_events : "records"

    orders {
        uuid id PK
        varchar order_number UK
        uuid buyer_id
        uuid checkout_id UK
        varchar order_status
        varchar payment_status_ref
        numeric grand_total
        varchar currency
        jsonb shipping_address_snapshot
        timestamptz created_at
    }
    shipments {
        uuid id PK
        uuid order_id
        uuid return_id
        varchar shipment_direction
        varchar carrier_code
        varchar tracking_number UK
        varchar shipment_status
        varchar label_s3_key
    }
```

### 3.2 Key Tables

| Sub-Domain | Table | Key Columns & Constraints |
|---|---|---|
| **Orders** | `orders` | `id UUID PK`, `order_number VARCHAR(40) UNIQUE`, `buyer_id UUID NOT NULL`, `checkout_id UUID UNIQUE`, `inventory_reservation_id UUID`, `order_status VARCHAR(32)`, `payment_status_ref VARCHAR(32)`, `subtotal`, `discount_total`, `tax_total`, `shipping_fee`, `grand_total`, `currency`, `shipping_address_snapshot JSONB`, `version BIGINT` |
| **Orders** | `order_items` | `id UUID PK`, `order_id UUID FK`, `product_id UUID`, `sku`, `title_snapshot`, `product_type` (`NEW`/`REFURBISHED`), `refurbishment_grade`, `quantity`, `unit_price`, `line_total` |
| **Orders** | `order_status_history` | Immutable audit table (`order_id`, `from_status`, `to_status`, `actor_id`, `actor_type`, `reason`, `created_at`). |
| **Orders** | `order_returns` & `order_return_items` | Return/exchange type (`RETURN` vs `EXCHANGE`), reason, approval status, `replacement_order_id UUID NULL`. |
| **Fulfillment** | `shipments` | `id UUID PK`, `order_id UUID NOT NULL`, `return_id UUID NULL`, `shipment_direction` (`OUTBOUND`, `REVERSE_PICKUP`), `carrier_code`, `tracking_number UNIQUE`, `awb_ref`, `label_s3_key`, `shipment_status` |
| **Fulfillment** | `shipment_tracking_events` | `id UUID PK`, `shipment_id UUID FK`, `carrier_event_id UNIQUE`, `carrier_status`, `mapped_status`, `location`, `occurred_at`, `raw_payload JSONB` (idempotent carrier webhook log). |
| **Infra** | `outbox_events` & `processed_events` | Messaging reliability tables. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_orders_and_returns.sql` — Orders, items, status history, returns/exchanges.
- `V2__init_fulfillment_shipments.sql` — Shipments and idempotent tracking events.
- `V3__init_outbox_and_processed_events.sql` — Messaging reliability tables.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `POST` | `/api/v1/internal/orders` | Internal (**M05** Checkout) | `Idempotency-Key` | Create `PENDING_PAYMENT` order from checkout snapshot. |
| `GET` | `/api/v1/orders` | `BUYER` (own) / `ADMIN` (`ORDER_READ`) | No | Paginated order list (`?page=0&size=20&status=...`). |
| `GET` | `/api/v1/orders/{orderId}` | `BUYER` (owner) / Staff (`ORDER_READ`) | No | Full order detail with item snapshots and shipment tracking summary. |
| `POST` | `/api/v1/orders/{orderId}/cancel` | `BUYER` (owner) / `ADMIN` (`ORDER_CANCEL`) | `Idempotency-Key` | Cancel order if within cancellable state; triggers inventory release & refund Saga. |
| `POST` | `/api/v1/orders/{orderId}/returns` | `BUYER` (owner) | `Idempotency-Key` | Submit return or exchange request. |
| `POST` | `/api/v1/admin/orders/{orderId}/returns/{returnId}/decision` | Staff (`RETURN_APPROVE`) | No | Approve/reject return and trigger reverse pickup shipment. |
| `GET` | `/api/v1/orders/{orderId}/shipments` | `BUYER` (owner) / Staff | No | View outbound/return shipments and tracking timeline. |
| `POST` | `/api/v1/webhooks/fulfillment/{carrierCode}` | Public (Webhook Auth/Signature Verified) | Carrier event ID | Idempotent ingestion of carrier tracking/delivery updates. |

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `OrderPlaced` (`revocart.orders.placed.v1`) -> M07, M04, M09, M10.
  - `OrderConfirmed`, `OrderCancelled`, `ReturnRequested`, `ReturnApproved` (`revocart.orders.lifecycle.v1`) -> M04 (Inventory), M07 (Refund), M09 (Notify), M10.
  - `ShipmentCreated`, `DeliveryStatusUpdated` (`revocart.fulfillment.shipment.v1`) -> M09 (Tracking SMS/email), M10.
- **Events Consumed:**
  - `PaymentCaptured` (from M07) -> `PENDING_PAYMENT` → `CONFIRMED` → initiates outbound shipment creation.
  - `PaymentFailed` (from M07) -> `PENDING_PAYMENT` → `CANCELLED` (releases inventory).
  - `RefundCompleted` (from M07) -> Updates return/cancellation refund completion state.

---

## 6. Security, Webhooks & Failure Recovery

- **Carrier Webhook Authentication:** Every inbound carrier webhook must validate HMAC signature/API secret from AWS Secrets Manager and deduplicate on `carrier_event_id` before updating `shipments`.
- **Buyer Resource Isolation:** Buyers can only access orders where `order.buyer_id == caller.userId`; partners **never** receive access to buyer order or address data.
- **Carrier Reconciliation Job:** Scheduled polling reconciles shipments stuck in `IN_TRANSIT` / `OUT_FOR_DELIVERY` if carrier webhooks are missed (`OPEN DECISION` on polling frequency).

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- `PaymentCaptured` event transitions order `PENDING_PAYMENT` → `CONFIRMED` and creates shipment idempotently (duplicate event ignored).
- Cancellation after `SHIPPED` rejected with `409 Conflict` / `400` (must use return flow).
- Duplicate carrier webhook delivery records only one `shipment_tracking_events` row.
- Buyer A requesting Buyer B's order receives `403`/`404`.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Courier / Logistics Provider | Select Indian shipping aggregator (e.g., Shiprocket, Delhivery, BlueDart) vs. direct carrier APIs. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Cancellation & Return Policy | Exact order cancellation cutoff state (e.g., before `LABEL_GENERATED` vs `SHIPPED`), return window days, and non-returnable categories. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Exchange Workflow | Whether exchange creates a new linked order immediately vs. after returned unit QC passes in M04. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Store Pickup Fulfillment | Whether orders support store pickup at M08 Store locations in addition to courier delivery. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Bundling | Order Management (#9) and Fulfillment (#11) bundled in M06 with separate tables and Saga transitions. |
