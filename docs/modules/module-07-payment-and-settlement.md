# Module 07 - Payment & Settlement

**Service:** `services/revocart-payment-service` (`revocart-payment-service`, port `8087`)
**Database:** `revocart_payments`
**Status:** `PARTIALLY IMPLEMENTED` — M07 V1–V4 schema and flows exist for COD and Razorpay online payments, checkout verification, webhooks, refunds, reconciliation, immutable audit and idempotent retries. Selling payouts remain direct payment recording. Remaining open decisions: production Razorpay credentials/flow, COD eligibility/limits, automatic refund on paid-order cancellation, settlement/reconciliation policy, real payout execution and supplier payments (OD-07/OD-09).
**Verification:** source review plus fresh checks on 2026-12-17: 8 payment-service tests (including `CodPaymentIntegrationTest`) passed, shared `IdempotencyFilterTest` passed, and the live COD retry flow passed against the gateway/backend. Live Razorpay checkout/webhook calls were not tested because local gateway credentials are not configured.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Payments ERD](../architecture/05-service-erds.md#6-m07-payments--revocart_payments) · [Buying Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#2-buying-cart-checkout-order-payment-and-fulfillment) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Own purchase payment records/status for buyer orders (`IMPLEMENTED` source: COD and Razorpay online flow; V3/V4 schema).
- Own selling payment/payout records/status for used-mobile acquisition, called by operations service (`IMPLEMENTED` direct recording, not bank/UPI transfer).
- Own payment refunds, gateway webhook event records, immutable payment audit logs and basic payment reconciliation (`IMPLEMENTED` source, V3).
- Buyer payment creation/history/refund viewing restricted to the owning customer; admin list/refund/audit/reconciliation APIs (`IMPLEMENTED`).
- Internal APIs for selling-payment recording/listing, payment stats and refund creation (`IMPLEMENTED`).
- No partner/seller payout/settlement exists; payouts are customer acquisition payouts and supplier payments are offline/external (`PLANNED` supplier payments/reconciliation, OD-09).
- **Remaining open scope:** production Razorpay credentials/merchant flow, COD eligibility/limits, automatic refund when a paid order is cancelled, reconciliation/settlement rules, real customer payout execution/tax/KYC withholding, invoices/GST settlement reporting (`PLANNED` / `OPEN BUSINESS DECISION`, OD-07/OD-12).

---

## 2. Implemented APIs

### Buyer (`ROLE_BUYER`, `/api/v1`; controller-level `@PreAuthorize("hasRole('BUYER')")`)
- `GET /payments` — own purchase payments (status filter/page)
- `GET /payments/{id}` — own purchase payment detail (ownership checked; 404 otherwise)
- `POST /payments` — create/pay for own order: validates order via order internal client; requires order `PENDING_PAYMENT`; rejects a duplicate active payment (`SUCCESS`, `PROCESSING`, `PAID_PENDING_CONFIRMATION`, `PENDING_COD`); accepts methods `UPI`, `CARD`, `NETBANKING`, `WALLET`, `COD`; reads optional `Idempotency-Key` header (max 120 chars).
  - Idempotency: a non-`FAILED` payment with the same user + key is replayed; a `FAILED` payment allows a retry with the same key as a new row (V4); key reuse for a different order returns `409 IDEMPOTENCY_KEY_REUSED`.
  - `COD`: inserts `PENDING_COD` and calls orders `payment-confirmed`; success audits `COD_PAYMENT_CONFIRMED`; confirmation failure marks the row `FAILED` with reason, audits `PAYMENT_FAILED`, and returns the error.
  - Online (`UPI`/`CARD`/`NETBANKING`/`WALLET`): inserts `PROCESSING`, calls Razorpay `createOrder` using configured credentials, stores `gateway_order_id` and `gateway_reference`, audits `GATEWAY_ORDER_CREATED`, and returns `PROCESSING`; gateway/config failure marks the row `FAILED` and audits `PAYMENT_FAILED`.
- `POST /payments/{id}/verify` — confirm a Razorpay checkout payment with `razorpayOrderId`, `razorpayPaymentId`, `razorpaySignature`; verifies HMAC signature with `RAZORPAY_KEY_SECRET`, stores gateway payment id/signature/`paid_at`, sets `PAID_PENDING_CONFIRMATION`, audits `PAYMENT_SIGNATURE_VERIFIED`, then calls order `payment-confirmed`; success sets `SUCCESS` + `PAYMENT_SUCCESS` audit; confirmation failure audits `ORDER_CONFIRMATION_PENDING` and leaves payment `PAID_PENDING_CONFIRMATION` so the verify call can be retried.
- `GET /payments/{id}/refunds` — own refunds for own payment.
- `GET /selling-payments` — own selling payout records (filtered by authenticated customer ID, requestId/status/page)

### Admin (`ROLE_ADMIN` at gateway; `/api/v1/admin/payments`, controller-level `@PreAuthorize("hasAnyAuthority('PAYMENT_READ', 'PAYMENT_REFUND', 'PAYMENT_RECONCILE', 'PAYOUT_EXECUTE')")`)
- `GET` — list payment records (`type=ALL|PURCHASE|SELLING`, status, query, pagination), union of purchase/selling payment views.
- `POST /{paymentId}/refunds` — create refund with `Idempotency-Key` header or body `idempotencyKey`; amount must be > 0, payment must be `SUCCESS`/`PARTIALLY_REFUNDED`, and amount cannot exceed the remaining refundable balance. Online refunds call Razorpay; COD refunds are recorded for manual completion. `payment_refunds.idempotency_key` is unique per `payment_id`.
- `GET /refunds` — list refunds (status, paymentId, pagination).
- `PATCH /refunds/{refundId}/status` — update refund status (`PROCESSING`, `COMPLETED`, `FAILED`); completed refunds update the purchase payment to `PARTIALLY_REFUNDED` or `REFUNDED`.
- `GET /audit` — list immutable payment/refund audit logs.
- `GET /reconciliation` — date-filtered payment/refund summary (`from`, `to`).

### Internal (`/internal/v1`, `X-Internal-Token` constant-time)
- `GET /payments/stats` — stats for reporting (purchase/refund totals and status counts, selling completed/failed counts/amount)
- `POST /selling-payments` — record selling payout outcome with payload: `sellingRequestId`, `sellingRequestReference`, `customerId`, `amount`, `currency`, `method` (`BANK_TRANSFER`, `UPI`, `CASH`, `CHEQUE`), `reference`, `outcome` (`COMPLETED`/`FAILED`), `failureReason`, `recordedBy`. Inserts `RC-SPAY...` reference and provider reference (or `SIM-...` if absent); **direct payment recording, not real payout transfer.**
- `GET /selling-payments` — internal query/filter (by sellingRequestId/status/page)
- `POST /payments/refunds` — create refund for a payment or order (`paymentId` or `orderId`, amount, reason, idempotencyKey, actorId).

**Public webhook:** `POST /api/v1/webhooks/payments/razorpay` is permitted at gateway/security and handled by `PaymentWebhookController`. It verifies `X-Razorpay-Signature` HMAC with `RAZORPAY_WEBHOOK_SECRET`, stores unique `(provider, event_id)` in `payment_webhook_events` (duplicates return `DUPLICATE`), and updates purchase/refund status for payment/refund events. Missing webhook secret returns `503 PAYMENT_WEBHOOK_NOT_CONFIGURED`; invalid signature returns `401 WEBHOOK_SIGNATURE_INVALID`.

---

## 3. Data & Integration

- V2 `payments.sql` stores `purchase_payments` and `selling_payments`; V3 `razorpay_refunds_and_audit.sql` adds gateway/COD/idempotency columns and the `payment_refunds`, `payment_webhook_events` and `payment_audit_logs` tables; V4 `payment_idempotency_history.sql` replaces the purchase idempotency unique index. See [Payments ERD](../architecture/05-service-erds.md#6-m07-payments--revocart_payments).
  - `purchase_payments`: unique `payment_reference` (`RC-PAY...`), order id/number, user id, amount/currency, method, `status IN ('PROCESSING','PAID_PENDING_CONFIRMATION','SUCCESS','FAILED','PENDING_COD','PARTIALLY_REFUNDED','REFUNDED')`, `gateway_reference`, `gateway_order_id`, `gateway_payment_id`, `gateway_signature`, `idempotency_key VARCHAR(120)`, `paid_at`, `failure_reason`, timestamps. Code lookup uses the latest row by `created_at DESC, id DESC`.
  - `selling_payments`: unique `payment_reference` (`RC-SPAY...`), selling request id/reference, customer id, amount/currency, method, `status IN ('COMPLETED','FAILED')`, `provider_reference`, `failure_reason`, `recorded_by`, timestamps. No idempotency key.
  - `payment_refunds`: unique `refund_reference`, `payment_id` FK, `order_id`, `user_id`, amount > 0/currency, reason, `status IN ('PROCESSING','COMPLETED','FAILED')`, `gateway_refund_id`, `idempotency_key` (unique per `payment_id`), `failure_reason`, `created_by`, timestamps.
  - `payment_webhook_events`: unique `(provider, event_id)`, event type, payload, `signature_verified`, `processing_status IN ('PROCESSED','IGNORED','FAILED')`, failure reason, received/processed timestamps.
  - `payment_audit_logs`: payment/refund references, action, actor, details, timestamp; trigger `trg_payment_audit_immutable` rejects UPDATE/DELETE.
- Calls orders internal `GET /internal/v1/orders/{id}`, `POST /internal/v1/orders/{id}/payment-confirmed` and (when configured) `POST /internal/v1/orders/{id}/cancel` via `OrderInternalClient`; no catalog/stock call from payment service. Reservation commit is performed by M06 against M04 when payment is confirmed.
- Razorpay integration uses `RazorpayClient` with `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `RAZORPAY_BASE_URL` and configured connect/read timeouts (`razorpay.*`). Online payment calls fail with `PAYMENT_GATEWAY_NOT_CONFIGURED` (503) if key credentials are missing; webhook calls fail with `PAYMENT_WEBHOOK_NOT_CONFIGURED` (503) if the webhook secret is missing. Secrets come from environment/config and are not stored in the database.
- Operations calls internal `POST /internal/v1/selling-payments` when admin records acquisition payment outcome; payment service stores `COMPLETED`/`FAILED`, operations updates its own selling request fields/history and notifies customer (in-app).
- Null-safe handling of missing request/reference/failureReason in selling-payment recording; validates required request/customer and amount > 0.
- `POST /payments` supports the shared `IdempotencyFilter` (max 120 chars; oversized key returns 400 `IDEMPOTENCY_KEY_TOO_LONG`; 2xx-4xx responses cached per key/path/user; 5xx not cached so retries reach the handler). `POST /selling-payments` has no idempotency key.
- `OrderInternalClient` and `RazorpayClient` use configured connect/read timeouts; no retry loop or circuit breaker exists. Payment create/verify/refund run inside transactional methods around remote calls; order-confirmation failures persist `FAILED` (create/COD) or `PAID_PENDING_CONFIRMATION` + `ORDER_CONFIRMATION_PENDING` audit (online verify) instead of rolling back the payment row.

### 3.1 Migration Safety Note - V4 Payment Idempotency Index

`V4__payment_idempotency_history.sql` drops the unique index `uq_purchase_payments_user_idempotency` on `(user_id, idempotency_key)` and adds the non-unique lookup index `idx_purchase_payments_user_idempotency` on `(user_id, idempotency_key, created_at DESC)`. This lets a buyer retry a `FAILED` payment with the same idempotency key while keeping the old `FAILED` row and its audit rows. The repository lookup picks the latest row by `created_at DESC, id DESC`.

- **Data cleanup needed before rollback:** the old unique index allowed one row per `(user_id, idempotency_key)`. New retries can leave several rows with the same key (a `FAILED` row plus a newer retry). Recreating the unique index fails until duplicate keys are resolved.
- **Rollback procedure:** do not edit `V4` after it has been applied (Flyway checksum). Use a new forward migration or manual SQL for the rollback, and first clear the key on older duplicate rows while keeping the latest payment:

```sql
-- 1. Inspect duplicate keys. Rollback requires this to return zero rows after cleanup.
SELECT user_id, idempotency_key, COUNT(*)
FROM purchase_payments
WHERE idempotency_key IS NOT NULL
GROUP BY user_id, idempotency_key
HAVING COUNT(*) > 1;

-- 2. Cleanup: keep the latest row per (user_id, idempotency_key), clear the key on older rows.
-- Older rows are kept for history and audit; only their idempotency_key is cleared.
UPDATE purchase_payments p
SET idempotency_key = NULL
WHERE p.idempotency_key IS NOT NULL
  AND EXISTS (
    SELECT 1 FROM purchase_payments n
    WHERE n.user_id = p.user_id
      AND n.idempotency_key = p.idempotency_key
      AND (n.created_at > p.created_at OR (n.created_at = p.created_at AND n.id > p.id))
  );

-- 3. Restore the V3 unique index and remove the V4 helper index.
CREATE UNIQUE INDEX IF NOT EXISTS uq_purchase_payments_user_idempotency
    ON purchase_payments (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
DROP INDEX IF EXISTS idx_purchase_payments_user_idempotency;
```

- **Impact of cleanup:** clearing `idempotency_key` on older rows means those older attempts are no longer returned by key lookup. Do this only when rolling back to the old one-active-row-per-key behavior.
- **No cleanup for audit history:** `purchase_payments` rows and immutable `payment_audit_logs` rows are intentionally kept for every retry. Do not delete them during rollback.
- **Behaviour depends on application code:** rolling back the schema alone does not restore old lookup behavior. The code that treats a `FAILED` row as retryable and reads the latest row must be reverted at the same time.

---

## 4. Security

- Buyer controller `hasRole('BUYER')` with ownership filters (purchase detail checks `user_id`, refunds check payment ownership, selling payments filter `customer_id`); admin routes and controller require `ROLE_ADMIN` at gateway and any of `PAYMENT_READ`, `PAYMENT_REFUND`, `PAYMENT_RECONCILE`, `PAYOUT_EXECUTE`; internal token validated constant-time; gateway denies `/api/v1/internal/**`.
- Webhook signature verification uses HMAC SHA-256 with `RAZORPAY_WEBHOOK_SECRET`; checkout verification uses HMAC SHA-256 with `RAZORPAY_KEY_SECRET`; invalid signatures are rejected and audited where applicable.
- No card/UPI credentials are stored; Razorpay secrets come from environment/config, not the database. Webhook payloads are stored in `payment_webhook_events` for processing and audit.
- Fine-grained per-action payment permission checks are **not** split by endpoint: any one of the four payment authority codes grants access to all admin payment endpoints (`PARTIALLY IMPLEMENTED`, OD-05).

---

## 5. Limitations / Open Business Decisions

- **OD-07 (`OPEN BUSINESS DECISION`):** production Razorpay credentials/merchant flow and method policies; COD eligibility/limits; automatic refund when a paid order is cancelled (current order cancellation does not call the payment service or create a refund automatically); settlement/reconciliation policy; customer payout provider/bank/UPI integration, tax/KYC withholding, payout retry policy; supplier payments/reconciliation.
- **OD-13 (`OPEN BUSINESS DECISION`):** idempotency/error contracts for flows other than implemented payment/refund keys, webhook retry/outbox resilience, internal client circuit breakers, tests/CI (fresh 2026-12-17 checks: 8 payment tests + 8 shared idempotency-filter tests passed; live COD/retry verified; live Razorpay calls not tested).
- **OD-12 (`OPEN BUSINESS DECISION`):** Kafka/config server integration for future payment events; current Kafka config in YAML is `CONFIGURED ONLY` with no producers/consumers.
- **Status:** `PARTIALLY IMPLEMENTED`; COD/Razorpay source flows and schema are present, while production PSP policy/credentials and several business decisions remain open.
