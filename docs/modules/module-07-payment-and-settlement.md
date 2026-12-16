# Module 07 - Payment & Settlement

**Service:** `services/revocart-payment-service` (`revocart-payment-service`, port `8087`)
**Database:** `revocart_payments`
**Status:** `PARTIALLY IMPLEMENTED` — implemented finalized-model source baseline (uncommitted) reconciled against expanded approved payments scope. Purchase payments are **simulated** (`SIM-...`) and selling payouts are **direct payment recording**; Razorpay (`SELECTED`) integration, webhooks/signature verification, refunds, reconciliation, COD and real payout transfers are `PLANNED`.
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Payments ERD](../architecture/05-service-erds.md#6-m07-payments--revocart_payments) · [Buying Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#2-buying-cart-checkout-order-payment-and-fulfillment) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Own purchase payment transaction records/status for buyer orders (`IMPLEMENTED` simulated flow).
- Own selling payment/payout transaction records/status for used-mobile acquisition, called by operations service (`IMPLEMENTED` direct recording, not bank/UPI transfer).
- Buyer payment creation/history restricted to owning customer; admin payment listing (`IMPLEMENTED`).
- Internal APIs for selling-payment recording/listing and payment stats (`IMPLEMENTED`).
- No partner/seller payout/settlement exists; payouts are customer acquisition payouts and supplier payments are offline/external (`PLANNED` supplier payments/reconciliation, OD-09).
- **Expanded scope not implemented:** Razorpay integration (`SELECTED`), PSP checkout/webhooks/signature verification, refunds/voids, reconciliation, COD payment handling, real customer payout execution/tax/KYC withholding, payment retries/idempotency keys, invoices/GST settlement reporting (`PLANNED`, OD-07).

---

## 2. Implemented APIs

### Buyer (`ROLE_BUYER`, `/api/v1`; controller-level `@PreAuthorize("hasRole('BUYER')")`)
- `GET /payments` — own purchase payments (status filter/page)
- `GET /payments/{id}` — own purchase payment detail (ownership checked; 404 otherwise)
- `POST /payments` — create/pay for own order: validates order via order internal client; requires order `PENDING_PAYMENT`; rejects if SUCCESS payment already exists; allows methods `UPI`, `CARD`, `NETBANKING`, `WALLET`; inserts `PROCESSING` with `gateway_reference = SIM-...`; calls orders `payment-confirmed`; updates to `SUCCESS` or `FAILED` with reason. **Simulated — no PSP call.**
- `GET /selling-payments` — own selling payout records (filtered by authenticated customer ID, requestId/status/page)

### Admin (`ROLE_ADMIN`, `/api/v1/admin/payments`, `@PreAuthorize("hasRole('ADMIN')")`)
- `GET` — list payment records (`type=ALL|PURCHASE|SELLING`, status, query, pagination), union of purchase/selling payment views. No admin detail/status mutation controller exists in current code.

### Internal (`/internal/v1`, `X-Internal-Token` constant-time)
- `GET /payments/stats` — stats for reporting (`totalPurchaseAmount`/success counts, failed counts, selling completed/failed counts/amount)
- `POST /selling-payments` — record selling payout outcome with payload: `sellingRequestId`, `sellingRequestReference`, `customerId`, `amount`, `currency`, `method` (`BANK_TRANSFER`, `UPI`, `CASH`, `CHEQUE`), `reference`, `outcome` (`COMPLETED`/`FAILED`), `failureReason`, `recordedBy`. Inserts `RC-SPAY...` reference and provider reference (or `SIM-...` if absent); **direct payment recording, not real payout transfer.**
- `GET /selling-payments` — internal query/filter (by sellingRequestId/status/page)

**Public webhook matcher:** `/api/v1/webhooks/payments/**` is permitted at gateway/security and routed to payment service, but no webhook controller/adapter/signature verification exists (`CONFIGURED ONLY`); prior audit showed downstream 500 rather than 404.

---

## 3. Data & Integration

- V2 `payments.sql` stores 2 tables: `purchase_payments` and `selling_payments` (separate to keep histories unmixed). See [Payments ERD](../architecture/05-service-erds.md#6-m07-payments--revocart_payments).
  - `purchase_payments`: unique `payment_reference` (`RC-PAY...`), order id/number, user id, amount/currency, method, `status IN ('PROCESSING','SUCCESS','FAILED','REFUNDED')` (code currently writes PROCESSING/SUCCESS/FAILED; `REFUNDED` unused), `gateway_reference`, `failure_reason`, timestamps.
  - `selling_payments`: unique `payment_reference` (`RC-SPAY...`), selling request id/reference, customer id, amount/currency, method, `status IN ('COMPLETED','FAILED')`, `provider_reference`, `failure_reason`, `recorded_by`, timestamps.
- Calls orders internal `GET /internal/v1/orders/{id}` and `POST /internal/v1/orders/{id}/payment-confirmed` via `OrderInternalClient`; no catalog/stock call from payment service. Reservation commit is performed by M06 against M04 when payment is confirmed.
- Operations calls internal `POST /internal/v1/selling-payments` when admin records acquisition payment outcome; payment service stores `COMPLETED`/`FAILED`, operations updates its own selling request fields/history and notifies customer (in-app).
- Null-safe handling of missing request/reference/failureReason in selling-payment recording; validates required request/customer and amount > 0.
- No idempotency key on `POST /payments` or `POST /selling-payments`; ambiguous retries can create duplicate rows or duplicate order-confirmation attempts (order service idempotent for confirmation already confirmed).
- Internal clients have no configured timeouts/retries/circuit breakers; payment create runs inside a transactional method with remote order confirmation call.

---

## 4. Security

- Buyer controller `hasRole('BUYER')` with ownership filters (purchase detail checks `user_id`, selling payments filter `customer_id`); admin controller `hasRole('ADMIN')` + admin matcher; internal token validated constant-time; gateway denies `/api/v1/internal/**`.
- Payment status changes intended for internal/admin flows are not exposed as buyer-only mutations except simulated purchase creation for own order.
- Fine-grained payment permission codes (`PAYMENT_READ`, `PAYMENT_REFUND`, `PAYMENT_RECONCILE`, `PAYOUT_EXECUTE` legacy seeds) are **not enforced** by this service (`PLANNED`, OD-05).
- No PCI/PSP secret handling because no PSP integration exists; secrets/config for Razorpay are `PLANNED` (OD-07/OD-12).

---

## 5. Limitations / Open Business Decisions

- **OD-07 (`OPEN BUSINESS DECISION`):** Razorpay (`SELECTED`) flow/methods/webhooks/signature verification; refunds and paid-order cancellation handling (current cancellation leaves payment `SUCCESS`); reconciliation; idempotency key format/scope; COD eligibility/limits; customer payout provider/bank/UPI integration, tax/KYC withholding, payout retry policy; supplier payments/reconciliation.
- **OD-13 (`OPEN BUSINESS DECISION`):** payment API/idempotency/error contract (webhook paths prior audit 500), internal call resilience/timeouts, tests/CI (historical 3 tests; fresh execution **`NOT VERIFIED`**).
- **OD-12 (`OPEN BUSINESS DECISION`):** Kafka/config server integration for future payment events; current Kafka config in YAML is `CONFIGURED ONLY` with no producers/consumers.
- **Status:** `PARTIALLY IMPLEMENTED`; simulation/direct-recording is explicitly current behavior, not approved production payment functionality; no source behavior was changed in this documentation pass.
