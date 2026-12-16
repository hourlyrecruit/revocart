# Module 06 - Order Management & Fulfillment

**Service:** `services/revocart-order-fulfillment-service` (`revocart-order-fulfillment-service`, port `8086`)
**Database:** `revocart_order_fulfillment`
**Status:** `PARTIALLY IMPLEMENTED` — implemented finalized-model source baseline (uncommitted) reconciled against expanded approved order/fulfillment scope. Orders now carry an M04 reservation reference; payment confirmation commits and cancellation releases inventory reservations. Courier/shipment tracking, delivery/pickup rules, returns/exchanges/warranty, invoices/GST and reviews are `PLANNED`.
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Orders ERD](../architecture/05-service-erds.md#5-m06-orders--revocart_order_fulfillment) · [Buying Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#2-buying-cart-checkout-order-payment-and-fulfillment) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Own buyer orders, order items/snapshots, order status lifecycle/history, cancellation, and admin fulfillment status progression (`IMPLEMENTED` baseline).
- Buyer-facing order lookup/cancellation restricted to owning customer (`IMPLEMENTED`).
- Admin order listing/detail/status management (`IMPLEMENTED`).
- Internal order creation/payment-confirmation/lookup/stats APIs for checkout, payment, and reporting services (`IMPLEMENTED`).
- Order notifications via M09 internal notification endpoint (`IMPLEMENTED` in-app only; email/SMS `PLANNED`).
- **Expanded scope not implemented:** pickup/delivery modes, shipping zones/serviceability/rates/subsidies, courier providers/shipment assignment/tracking webhooks/labels, returns/exchange/warranty workflow, GST invoices/reporting, reviews linked to delivered orders (`PLANNED`, OD-10/OD-13). No multi-vendor order splitting (RevoCart is single retailer).

---

## 2. Implemented APIs

### Buyer (`ROLE_BUYER`, `/api/v1/orders`)
- `GET /` — own orders list (status/query/pagination)
- `GET /{id}` — own order detail (cross-customer returns 404)
- `POST /{id}/cancel` — cancel eligible own order (`PENDING_PAYMENT` or `CONFIRMED`); releases the linked M04 reservation (active hold or committed sale); writes status history; no payment refund call.

### Admin (`ROLE_ADMIN`, `/api/v1/admin/orders`, `@PreAuthorize("hasRole('ADMIN')")`)
- `GET` — list orders with filters/pagination
- `GET /{id}` — order detail
- `POST /{id}/status` — update fulfillment/order status with history; allowed transitions: `PENDING_PAYMENT -> CANCELLED`, `CONFIRMED -> PACKED | CANCELLED`, `PACKED -> SHIPPED`, `SHIPPED -> DELIVERED`; target set `{CONFIRMED, PACKED, SHIPPED, DELIVERED, CANCELLED}`; cancelling releases the M04 reservation.

### Internal (`/internal/v1/orders`, `X-Internal-Token` constant-time)
- `POST /` — create order from checkout (status `PENDING_PAYMENT`, items/shipping snapshot, optional `reservationReference`, history entry "Order placed.")
- `GET /{id}` — order lookup for payment/checkout
- `POST /{id}/payment-confirmed` — mark order `CONFIRMED` from payment service (`PENDING_PAYMENT -> CONFIRMED`; commits the linked M04 reservation; idempotent for already CONFIRMED/PACKED/SHIPPED/DELIVERED; sends `ORDER_CONFIRMED` notification)
- `GET /stats` — order stats for reporting

**Gateway:** routes `/api/v1/orders/**`, `/api/v1/admin/orders/**`, `/api/v1/webhooks/fulfillment/**` (webhook path permitted at gateway/security but **no handler exists**; `CONFIGURED ONLY`, prior audit returned downstream 500 rather than 404). No partner/seller routes.

---

## 3. Data & Integration

- V2 `orders.sql` stores 3 tables: `orders` (unique `order_number`, `user_id`, `status`, subtotal/shipping_fee/total/currency, shipping address fields, timestamps), `order_items` (order FK; product id + snapshot sku/name/image_url/product_type/unit_price/quantity/line_total), `order_status_history` (order FK, from/to status, actor id/role, note, occurred_at). V3 `order_inventory_reservations.sql` adds `orders.reservation_reference` with a partial unique index. Order snapshots are captured at purchase time in `order_items`; there is no separate checkout snapshot table in M05. See [Orders ERD](../architecture/05-service-erds.md#5-m06-orders--revocart_order_fulfillment).
- `InventoryInternalClient` commits/releases the M04 reservation by opaque reference; the reservation state itself remains authoritative in M04. The former catalog stock-restore client/usage was removed.
- Payment service confirms payment via internal `POST /internal/v1/orders/{id}/payment-confirmed`; checkout creates orders via internal `POST /internal/v1/orders`.
- Customer ownership check in `loadOrder(orderId, ownerFilter)` enforces `order.user_id == jwt subject` (returns 404 on mismatch).
- **Consistency caveats:** commit/release is a synchronous remote call inside the local order transaction with no outbox/idempotency key (the M04 operations are idempotent by reservation reference). A late payment after reservation expiry returns a conflict rather than inventing a re-reservation rule. Paid order cancellation releases inventory but leaves purchase payment `SUCCESS` with no refund/void (`PLANNED`, OD-07).
- Status values are not DB-CHECK constrained (VARCHAR), enforced in service transition checks (`PENDING_PAYMENT`, `CONFIRMED`, `PACKED`, `SHIPPED`, `DELIVERED`, `CANCELLED`).

---

## 4. Security

- Buyer methods `@PreAuthorize("hasRole('BUYER')")` and ownership checks; admin controller `@PreAuthorize("hasRole('ADMIN')")` + `/api/v1/admin/**` matcher; internal token validated constant-time. Gateway applies broad `ADMIN`/`BUYER` group to `/api/v1/orders/**`.
- Webhook route permitted at gateway/security layer; no signature verification/handler exists (`PLANNED`, OD-07/OD-10).
- No fine-grained permission checks (`ORDER_READ`/`ORDER_CANCEL`/`RETURN_APPROVE` legacy seed rows not enforced) — permission groups/cross-service enforcement `PLANNED` (OD-05).

---

## 5. Limitations / Open Business Decisions

- **OD-07 (`OPEN BUSINESS DECISION`):** paid-order cancellation/refund/void handling, payment confirmation idempotency/webhooks, COD order lifecycle.
- **OD-10 (`OPEN BUSINESS DECISION`):** carrier/fulfillment provider integration, shipping labels, delivery tracking webhooks, delivery/pickup rules/serviceability, detailed fulfillment statuses/cancellation rules after shipment, returns/exchanges/warranty and refund integration, GST invoices/numbering.
- **OD-08 (direction approved; runtime `NOT VERIFIED`):** orders store the M04 reservation reference; payment commit and cancellation release are source-implemented. Exact TTL/payment-failure handling remains configurable/pending; remote calls are synchronous without outbox.
- **OD-13 (`OPEN BUSINESS DECISION`):** error contract for unimplemented webhook route (prior audit 500), idempotency keys, internal call resilience/timeouts, tests/CI gaps.
- **Status:** `PARTIALLY IMPLEMENTED`; fresh execution **`NOT VERIFIED`**. Historical tests: 3 passed.
