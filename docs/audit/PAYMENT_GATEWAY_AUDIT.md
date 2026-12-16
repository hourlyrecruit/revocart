# RevoCart Payment & Gateway Audit

**Audit date:** 2026-12-15
**Scope:** Payment service code, gateway/payment/payout/refund/webhook/signature/reconciliation paths, related order/operations integration, configuration, DB tables, tests, runtime smoke evidence.

**No secrets/credentials were exposed in this audit.** No payment gateway credentials or provider API keys exist in the repository because no real PSP integration is implemented.

---

## 1. Overall Classification

| Capability | Classification | Summary |
|---|---|---|
| Buyer purchase payments (`POST /api/v1/payments`) | **SIMULATED PAYMENT** | Generates `SIM-<12 hex>` gateway reference; no external PSP call; directly marks payment `SUCCESS` after internal order confirmation |
| Selling/payout payments (admin recording via operations → internal payments) | **DIRECT PAYMENT RECORDING** | Admin records `COMPLETED`/`FAILED` outcome and optional reference; `SIM-…` provider reference generated if missing; no money movement integration |
| Real gateway integration (PSP SDK/API/client) | **NOT IMPLEMENTED** | No gateway dependency, config, credential properties, HTTP client, or provider adapter in payment service |
| Payment webhooks + signature verification | **NOT IMPLEMENTED** | Security/gateway matchers permit `/api/v1/webhooks/payments/**`, but no controller/handler/signature code exists; routed fake webhook returns 500 |
| Refunds / cancellation refund / chargeback | **NOT IMPLEMENTED** | Paid order cancellation restores stock but leaves payment `SUCCESS`; no refund API/table/state |
| Reconciliation / settlement reporting | **NOT IMPLEMENTED** | Only aggregate stats over locally recorded payments; no provider settlement import/matching/audit |
| Payment status polling/confirmation from provider | **NOT IMPLEMENTED** | Status set internally; no outbound provider query |

**Overall verdict:** `SIMULATED PAYMENT` for purchase flow and `DIRECT PAYMENT RECORDING` for selling payouts. This is a placeholder/demo payment baseline, not a real gateway integration. It is not safe for real financial transactions.

---

## 2. Code & Data Inspected

### M07 Payment service
- `com.revocart.payment.service.PaymentService` — all payment logic (purchase creation, own listing/detail, selling payout recording, internal listing, admin union listing, stats).
- `com.revocart.payment.client.OrderInternalClient` — get order, confirm order payment (`/internal/v1/orders/{id}`, `/internal/v1/orders/{id}/payment-confirmed`).
- `controller/PaymentController` (`GET /api/v1/payments`, `GET /api/v1/payments/{id}`, `POST /api/v1/payments`, `GET /api/v1/selling-payments`; `hasRole('BUYER')`), `AdminPaymentController` (`GET /api/v1/admin/payments`; `hasRole('ADMIN')`), `InternalPaymentController` (`GET /internal/v1/payments/stats`, `POST /internal/v1/selling-payments`, `GET /internal/v1/selling-payments` with `X-Internal-Token` constant-time check).
- SecurityConfig: stateless resource server; permits `/internal/**` at filter level (controller token check), permits `/api/v1/webhooks/payments/**`, guards `/api/v1/admin/**` with `ADMIN`, method-level buyer/admin guards.
- DB migrations: `V1__initial_schema.sql`, `V2__payments.sql` → tables `purchase_payments`, `selling_payments` (status checks, amount >= 0, unique payment references; no foreign keys to other service DBs).
- Order integration: `orderfulfillment.service.OrderService` (`markPaymentConfirmedInternal`, `cancelOwn`, `adminUpdateStatus`, `restoreStock`, notification client).
- Operations integration: `operations.service.SellingRequestService` (`initiatePaymentAdmin`, `recordPaymentAdmin` calling `PaymentInternalClient`).
- Reporting: payment stats section (`/internal/v1/payments/stats`) consumed by reporting (service currently fails startup).

### Configuration
- No payment gateway/provider config keys in any `application.yml` or `.env.example`.
- `X-Internal-Token` shared secret used for payment internal endpoints and operations→payments client (same default local token as all services; no payment-specific credentials).
- No provider SDK dependencies (only standard web/JPA/JDBC/Flyway/Kafka stubs in payment POM).

---

## 3. Purchase Payment Flow (Actual Behavior)

1. Buyer calls `POST /api/v1/payments` with `{ orderId, method }` (`UPI`, `CARD`, `NETBANKING`, `WALLET`; other method → 400 `INVALID_PAYMENT_METHOD`).
2. Service calls `OrderInternalClient.getOrder(orderId)`.
   - Order not found/other user's order → 404 `ORDER_NOT_FOUND` (ownership check compares `order.userId` to JWT subject).
   - Order status must be `PENDING_PAYMENT`, else 409 `ORDER_NOT_PAYABLE`.
   - If a `SUCCESS` purchase payment already exists for the order → 409 `ORDER_ALREADY_PAID` (count query, not a DB uniqueness guarantee).
3. Amount/currency/order number are taken from the order service response (`total`, `currency` default INR, `orderNumber`) — client cannot supply amount (good).
4. Generates payment UUID, `payment_reference = RC-PAY-<yyyyMMdd>-<6 hex>`, and `gatewayReference = "SIM-" + random 12 hex`. No external network call is made to any payment provider.
5. Inserts `purchase_payments` row status `PROCESSING`.
6. Calls `OrderInternalClient.confirmOrderPayment(orderId, paymentId, paymentReference, userId)`; order service transitions `PENDING_PAYMENT → CONFIRMED`, appends status history, calls notification service.
   - If this call throws, local payment row is updated to `FAILED` with reason "Order confirmation failed." and exception rethrown (note: order service may already have committed confirmation if failure happens after remote commit; no distributed transaction).
7. Updates payment to `SUCCESS`, `completed_at = NOW()`, returns payment detail (201 at controller).

**Properties:**
- Synchronous, single-step simulated success; no redirect/authorization/capture/3DS/OTP-from-PSP.
- No real gateway reference, no provider signature, no webhook callback.
- At-least-once/duplicate protection relies on count query inside local transaction; concurrent requests could race (no unique partial index on `purchase_payments(order_id) WHERE status='SUCCESS'`; only unique payment reference).
- The `gateway_reference` column is populated with a locally generated `SIM-…` value, which could mislead consumers if treated as provider evidence.

**Runtime smoke evidence:**
- `POST /api/v1/payments` returned 201 with `gatewayReference` starting `SIM-`; order became `CONFIRMED`.
- Buyer payment list/detail + admin payment list returned 200.
- Another buyer's payment detail returned 404 `PAYMENT_NOT_FOUND`.
- Payment status changed to `SUCCESS` without any provider call.

---

## 4. Selling / Payout Flow (Actual Behavior)

1. Operations acquisition lifecycle: admin calls `POST /api/v1/admin/selling-requests/{id}/payment/initiate` then `POST /api/v1/admin/selling-requests/{id}/payment/record` with outcome (`COMPLETED`/`FAILED`), method (`BANK_TRANSFER`, `UPI`, `CASH`, `CHEQUE`), optional external reference, failure reason.
2. Operations calls `PaymentInternalClient.recordSellingPayment` → `POST /internal/v1/selling-payments` on payment service with `X-Internal-Token`.
3. Payment service validates required IDs, amount > 0, outcome `COMPLETED`/`FAILED`, method whitelist; generates `RC-SPAY-<date>-<hex>` payment reference; uses provided reference or generates `SIM-<12 hex>` provider reference; inserts into `selling_payments` with `recorded_by`; returns detail.
4. Buyer can view own selling payments via `GET /api/v1/selling-payments?requestId=`; admin sees them in `/api/v1/admin/payments?type=SELLING`.
5. No bank/UPI/payout provider call, no bank account validation, no transfer initiation, no payout status polling, no retries/DLT for failed payouts beyond manual admin transitions.

**Runtime smoke evidence:**
- Selling request progressed through payment pending → record `COMPLETED` → `PAYMENT_COMPLETED` → `COMPLETED`; payment reference `RC-SPAY-…`; buyer selling payments + admin type=SELLING list returned 200.
- No money transfer occurred (by design of smoke).

**Admin listing:** `GET /api/v1/admin/payments` unions purchase/selling rows with optional `type=ALL|PURCHASE|SELLING`, status, and search query; parameterized SQL; amount/status mapping.

---

## 5. Webhooks & Signature Verification

- Gateway `GatewaySecurityConfig` permits `/api/v1/webhooks/**` unauthenticated; payment service SecurityConfig permits `/api/v1/webhooks/payments/**`; gateway has route path `/api/v1/webhooks/payments/**` to payment service.
- **No webhook controller or handler exists in payment service**; no `@RequestBody` webhook DTO, no HMAC/signature verification, no timestamp/replay protection, no provider event mapping, no idempotency/event storage.
- Runtime smoke: `GET /api/v1/webhooks/payments/fake` through gateway returned 500 `INTERNAL_ERROR` from payment service's generic exception handler (unknown path/no handler) rather than 404.
- Similar unimplemented webhook matchers/routes exist for fulfillment (`/api/v1/webhooks/fulfillment/**`) and notifications (`/api/v1/webhooks/notifications/**`) — also no handlers.

**Risk:** current unauthenticated webhook matchers and route prefixes are harmless only because no handler exists; once handlers are added they must implement mandatory signature verification, timestamp/replay protection, IP allowlisting if applicable, idempotent event persistence, and raw-body signature validation before any state change.

---

## 6. Refunds, Cancellations, Reconciliation

- **Refund API/table/state:** not implemented. Payment statuses visible in code/SQL are `PROCESSING`, `SUCCESS`, `FAILED` for purchase payments; `COMPLETED`, `FAILED` for selling payments. No `REFUNDED`/`PARTIALLY_REFUNDED`/`CANCELLED` transitions.
- **Paid order cancellation defect (verified at runtime):**
  - Order was confirmed after simulated payment.
  - Buyer cancelled the order (`POST /api/v1/orders/{id}/cancel` returned 200); order became `CANCELLED`; stock was restored (runtime observed stock 5 → after order/placement 4 → after cancel 5).
  - The corresponding purchase payment remained `SUCCESS` with its `SIM-…` gateway reference; no refund record, no negative/compensating payment, no notification/callback.
  - `OrderService.cancelOwn` allows cancel when status is `PENDING_PAYMENT` or `CONFIRMED`; only restores catalog stock and updates order status/history. It does not call payment service.
  - Admin status update to `CANCELLED` similarly restores stock without payment refund.
- **Reconciliation/settlement:** not implemented. `/internal/v1/payments/stats` sums local `purchase_payments` (`SUCCESS`) and `selling_payments` (`COMPLETED`), exposing `purchaseRevenue`, `purchaseCount`, `purchaseFailedCount`, `sellingPaidAmount`, `sellingCompletedCount`, `sellingFailedCount`. There is no provider-side settlement/reconciliation job or mismatch report.
- **Financial audit trail:** statuses/completed timestamps/failure_reason are stored; no immutable payment ledger, no idempotency keys, no provider event log, no refund/void audit.

---

## 7. Security Assessment (Payment-Specific)

**Good:**
- Buyer ownership enforced by JWT subject and DB filters; cross-buyer access returns 404 (runtime verified).
- Admin listing requires `ADMIN` at gateway + controller.
- Internal selling-payment endpoints require `X-Internal-Token` constant-time comparison; wrong/missing token tested 403.
- Purchase amount/currency/order number derived from order service, not client input.
- Method whitelists and status checks enforced manually; order must be `PENDING_PAYMENT`.
- No hardcoded gateway credentials/secrets (none exist).
- SQL queries use parameterized values; dynamic admin listing sorts only static SQL.

**Gaps/Risks:**
- **Shared static internal token** protects the ability to record selling payments (`POST /internal/v1/selling-payments`) and read payment stats; default value is committed and service ports are reachable directly — anyone with token/network access can create payout records. High severity in deployed/shared environments.
- **Webhook endpoints permitted without authentication/verification** (currently no handler; future risk).
- **Concurrency/idempotency:** duplicate payment creation guarded only by pre-insert count query; no idempotency key or unique constraint for one successful payment per order; retries/duplicate client calls need DB-level protection.
- **No without-refund cancel guard:** confirmed orders can be cancelled without refund; potential financial loss/inconsistent states.
- **Simulated `gatewayReference`** could be mistaken for real provider evidence in downstream reporting/admin UI.
- Admin can record a selling payout as `COMPLETED` with an arbitrary/blank reference (blank becomes `SIM-…`); no second-person approval/audit beyond `recorded_by`.
- No rate limiting enforced in payment service itself beyond gateway `/api/v1/payments/**` 20/min policy; direct service port bypasses gateway rate limits.
- No PCI-DSS scope considerations/card data handling because no real card processing exists; when real gateway is added, ensure card data never touches RevoCart services.

---

## 8. Test Coverage

| Area | Automated tests | Runtime smoke |
|---|---|---|
| Payment creation/ownership/detail/list | 3 module tests only (Foundation context/security; see `TESTING_AND_VERIFICATION.md`) — no `PaymentService` behavior tests found | Verified create 201, detail/list 200, cross-buyer 404, admin list 200 |
| Selling payout recording | No dedicated tests | Verified via operations lifecycle, record `COMPLETED`, internal endpoint 200 |
| Order/payment confirmation orchestration | No payment/order integration tests | Verified order became `CONFIRMED` |
| Webhook/signature | No tests | Fake webhook returns 500 (no handler) |
| Refunds/cancel | No tests | Verified paid cancel leaves payment `SUCCESS` |
| Gateway provider calls | N/A (none) | N/A (simulated only) |
| Reporting payment stats | Reporting tests mock/unit only; service can't start | Reporting 503 |

`PaymentServiceApplicationIT` exists as a context test class but Failsafe is not configured in the payment module, so only Surefire tests ran (3 tests, 0 failures).

---

## 9. Required Before Any Real Financial Use

1. Choose and integrate a real PSP/payout provider via an adapter boundary; store credentials in a secrets manager (never in repo/config plaintext); never log/return secrets.
2. Implement provider-initiated webhook controller with raw-body HMAC/signature verification, timestamp/replay protection, idempotent event table, and explicit state machine (`CREATED/PENDING/AUTHORIZED/CAPTURED/FAILED/REFUNDED/...`).
3. Add DB-level constraints/idempotency (e.g., unique successful payment per order, idempotency keys, optimistic locking) and transactional outbox for payment/order notifications.
4. Implement refund/cancellation orchestration connecting order cancellation and payment refund with compensating saga/outbox and audit; block order cancellation/refund states consistently.
5. Implement settlement/reconciliation download/import, mismatch detection, manual resolution audit, and finance reporting.
6. Integrate real payout provider with bank-account validation, KYC/tax rules if required, payout status polling/webhooks, retry/failure handling, dual control/audit.
7. Harden internal auth (remove shared default token, per-service auth/mTLS, no direct external exposure of service ports), rate limiting, monitoring/alerts for failed payments and payout anomalies.
8. Do not expose `SIM-…` references as gateway evidence in production; clearly mark simulated mode or disable in production profile.

---

## 10. Runtime Smoke Evidence Summary (No Real Transactions)

- Purchase payment created with generated `SIM-…` reference; 201; order confirmed; payment `SUCCESS`.
- Selling payment recorded `COMPLETED` with `RC-SPAY-…` reference during acquisition flow; visible to buyer/admin.
- Paid order cancellation restored stock while payment remained `SUCCESS` with no refund (financial consistency gap).
- Fake payment webhook path through gateway returned 500 (no handler).
- No external payment gateway, bank, or payout calls were made; no real financial transactions or payouts occurred during this audit.
