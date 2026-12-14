# Module 07 — Payment & Financial Settlement

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 3 — Commerce  
**Reconciled Proposed Service(s):** #10 Payment Service (`revocart-payment-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 07 is the isolated financial transaction owner for RevoCart:
- Payment gateway integration (**Razorpay** — proposed baseline).
- Payment intent / gateway order creation (`Idempotency-Key` enforced).
- Payment authorization & capture lifecycle tracking.
- Verified inbound webhook processing and duplicate callback protection.
- Refund initiation, tracking, and gateway status synchronization.
- Active reconciliation of uncertain/timed-out gateway transactions.
- Partner payout / settlement execution records (decoupled from buyer collections).

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream** | **M05** Cart & Checkout | Calls M07 to initiate payment intent during checkout confirm |
| **Upstream (Async)** | **M06** Order Management | Consumes `OrderCancelled` / `ReturnApproved` to initiate refunds; updates order payment state via `PaymentCaptured` / `PaymentFailed` / `RefundCompleted` |
| **Upstream (Async)** | **M02** Partner & Procurement | Provides PO/payable settlement references for partner payout records |
| **Peer** | **M08** Repair Service | Optional payment collection for customer-approved paid repairs (`OPEN DECISION`) |
| **Downstream (Async)** | **M09** Notification & **M10** Analytics | Payment receipts, refund confirmations, reconciled financial reporting |
| **External** | **Razorpay** (`PROPOSED`) | Payment orders, captures, refunds, payouts (if RazorpayX adopted `OPEN DECISION`), webhooks |
| **Secrets** | **AWS Secrets Manager** | Stores Razorpay API key/secret and webhook signing secret exclusively for M07 |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **Zero Raw Card Storage:** Never store raw card numbers, CVV, expiry, or UPI PINs anywhere in M07 databases, logs, or events.
2. **Timeout ≠ Failure Rule:** Never assume a network timeout during payment or refund calls means failure; mark as `RECONCILIATION_REQUIRED` and query Razorpay APIs.
3. **Separate Buyer & Partner Ledgers:** Partner payout records are strictly decoupled from buyer payment collection.
4. **No Order Lifecycle Ownership:** **M06 Order Management** owns order state; M07 owns financial transaction state.

---

## 2. Domain Model & State Transitions

### 2.1 Payment Transaction State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> CREATED: Payment intent created + Razorpay order issued
    CREATED --> AUTHORIZED: Gateway authorized callback
    CREATED --> CAPTURED: Direct auto-capture webhook verified
    CREATED --> RECONCILIATION_REQUIRED: Timeout / uncertain gateway outcome
    AUTHORIZED --> CAPTURED: Capture confirmed
    AUTHORIZED --> FAILED: Authorization voided / expired
    RECONCILIATION_REQUIRED --> CAPTURED: Gateway reconciliation confirms success
    RECONCILIATION_REQUIRED --> FAILED: Gateway reconciliation confirms failure
    CREATED --> FAILED: Confirmed gateway failure
    CAPTURED --> PARTIALLY_REFUNDED: Partial refund completed
    CAPTURED --> REFUNDED: Full refund completed
    PARTIALLY_REFUNDED --> REFUNDED: Remaining amount refunded
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

**Database / Schema Ownership:** `revocart_payments` (strictly isolated credentials and encryption).

### 3.1 ER Diagram

```mermaid
erDiagram
    payment_transactions ||--o{ payment_attempts : "tracks"
    payment_transactions ||--o{ payment_refunds : "refunds"
    payment_transactions ||--o{ payment_gateway_webhooks : "correlates"
    partner_payouts ||--o{ partner_payout_items : "settles"

    payment_transactions {
        uuid id PK
        uuid order_id
        uuid buyer_id
        varchar idempotency_key UK
        varchar gateway_provider
        varchar gateway_order_ref UK
        varchar gateway_payment_ref UK
        numeric amount
        varchar currency
        varchar status
        bigint version
        timestamptz created_at
    }
    payment_refunds {
        uuid id PK
        uuid payment_id FK
        varchar idempotency_key UK
        varchar gateway_refund_ref UK
        numeric amount
        varchar status
        varchar reason
    }
    partner_payouts {
        uuid id PK
        uuid partner_id
        varchar idempotency_key UK
        varchar payout_ref UK
        numeric total_amount
        varchar currency
        varchar status
        uuid approved_by_admin_id
    }
```

### 3.2 Key Tables

| Table | Key Columns & Constraints | Purpose |
|---|---|---|
| `payment_transactions` | `id UUID PK`, `order_id UUID NOT NULL`, `buyer_id UUID NOT NULL`, `idempotency_key VARCHAR(100) UNIQUE`, `gateway_provider VARCHAR(32)`, `gateway_order_ref UNIQUE`, `gateway_payment_ref UNIQUE`, `amount NUMERIC(12,2) > 0`, `currency VARCHAR(3)`, `status VARCHAR(32)`, `version BIGINT` | Authoritative buyer payment record. |
| `payment_attempts` | `id UUID PK`, `payment_id FK`, `attempt_no`, `gateway_status`, `error_code` (sanitized), `created_at` | Tracks payment attempts & timeouts. |
| `payment_refunds` | `id UUID PK`, `payment_id FK`, `idempotency_key UNIQUE`, `gateway_refund_ref UNIQUE`, `amount NUMERIC(12,2) > 0`, `status` (`INITIATED`, `PROCESSING`, `COMPLETED`, `FAILED`, `RECONCILIATION_REQUIRED`), `initiated_by`, `reason` | Refund lifecycle with total-refunded <= captured guard. |
| `payment_gateway_webhooks` | `id UUID PK`, `provider`, `gateway_event_id UNIQUE NOT NULL`, `event_type`, `signature_verified BOOLEAN NOT NULL`, `payload_hash`, `processing_status`, `received_at` | Deduplicates and audits inbound Razorpay webhooks. |
| `payment_reconciliation_logs` | `id UUID PK`, `target_type` (`PAYMENT`/`REFUND`), `target_id UUID`, `local_status`, `gateway_status`, `resolved BOOLEAN`, `notes`, `checked_at` | Tracks automated & manual reconciliation runs. |
| `partner_payouts` & `partner_payout_items` | `id UUID PK`, `partner_id UUID`, `po_id UUID`, `settlement_ref`, `amount`, `status`, `approved_by_admin_id`, `gateway_payout_ref` | Partner settlement execution records (audited). |
| `outbox_events` & `processed_events` | Transactional Outbox and Kafka deduplication. | Reliable async publishing. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_payment_transactions_and_refunds.sql`
- `V2__init_webhooks_reconciliation_and_payouts.sql`
- `V3__init_outbox_and_processed_events.sql`

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Caller / Permission | Idempotency | Description |
|---|---|---|---|---|
| `POST` | `/api/v1/internal/payments/intents` | Internal (**M05** / **M08**) | **`Idempotency-Key` Required** | Create payment transaction & Razorpay order reference. |
| `GET` | `/api/v1/payments/{paymentId}` | `BUYER` (owner) / `ADMIN` (`PAYMENT_READ`) | No | Retrieve safe payment status (never exposes secrets). |
| `POST` | `/api/v1/webhooks/payments/razorpay` | Public (Razorpay Signature Verified) | Gateway Event ID | Verify `X-Razorpay-Signature` HMAC-SHA256, store webhook, update payment/refund state, emit outbox event. |
| `POST` | `/api/v1/admin/payments/{paymentId}/refunds` | `ADMIN` (`PAYMENT_REFUND`) | **`Idempotency-Key` Required** | Initiate full or partial refund (audited). |
| `POST` | `/api/v1/admin/payments/{paymentId}/reconcile` | `ADMIN` (`PAYMENT_RECONCILE`) | No | Force synchronous status query to Razorpay for uncertain payments. |
| `POST` | `/api/v1/admin/partner-payouts` | `ADMIN` (`PAYOUT_EXECUTE`) | **`Idempotency-Key` Required** | Record/initiate partner settlement payout against verified PO payables. |

### 4.2 Key DTO (`PROPOSED — REQUIRES APPROVAL`)

**`CreatePaymentIntentResponse`:**
```json
{
  "paymentId": "0193f209-...",
  "orderId": "0193f205-...",
  "gatewayProvider": "RAZORPAY",
  "gatewayOrderRef": "order_Rzp123456",
  "amount": 43000.00,
  "currency": "INR",
  "status": "CREATED"
}
```

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `PaymentAuthorized`, `PaymentCaptured`, `PaymentFailed` (`revocart.payment.status.v1`) -> M06 (Order confirmation/cancellation), M05, M09, M10.
  - `RefundCompleted` (`revocart.payment.settlement.v1`) -> M06, M09, M10.
  - `PartnerPayoutRecorded` (`revocart.payment.settlement.v1`) -> M02 (Procurement payable sync), M09, M10.
- **Events Consumed:**
  - `OrderCancelled` / `ReturnApproved` (from M06) -> Initiates automated refund where payment was `CAPTURED` (`OPEN DECISION` on auto-refund vs admin approval threshold).

---

## 6. Security, Webhook Verification & Reconciliation

- **HMAC Signature Verification:** Reject any Razorpay webhook failing constant-time HMAC-SHA256 verification with `401 Unauthorized` / `400 Bad Request` and log a security alert (without logging the signature secret).
- **Scheduled Reconciliation Job (`PROPOSED — REQUIRES APPROVAL`):** Polls Razorpay Orders/Payments/Refunds APIs for any local record stuck in `CREATED` / `AUTHORIZED` / `RECONCILIATION_REQUIRED` beyond threshold (`OPEN DECISION`), updating state and emitting missing outbox events.
- **Log Masking:** Mask payment method metadata, tokens, and personal contact fields in structured logs.

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Invalid `X-Razorpay-Signature` returns `401`/`400` and does not mutate payment state.
- Duplicate Razorpay webhook (`gateway_event_id` replay) returns `200 OK` without emitting duplicate `PaymentCaptured` events.
- Network timeout during refund call puts refund into `RECONCILIATION_REQUIRED`, not `FAILED`, and subsequent reconciliation succeeds cleanly.
- Partial refund sum exceeding captured amount is rejected (`400` / `409`).

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Razorpay Capture Mode | Auto-capture on payment vs. two-step authorize-then-capture on shipment/confirmation. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Cash on Delivery (COD) | Whether COD is supported in Phase 3 alongside online Razorpay payments. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Partner Payout Execution | Automated payout API (e.g., RazorpayX / bank transfer integration) vs. manual bank transfer ledger recording in M07. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Repair Payments | Whether repair estimates in M08 use M07 Razorpay intents or in-store POS settlement. |
| `PROPOSED — REQUIRES APPROVAL` | Financial Schema & Reconciliation | `payment_transactions`, `payment_gateway_webhooks`, `payment_reconciliation_logs`, and active Razorpay reconciliation pattern. |
