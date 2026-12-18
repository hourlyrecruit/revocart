# Module 06 - Order Management & Fulfillment

**Service:** `services/revocart-order-fulfillment-service` (`revocart-order-fulfillment-service`, port `8086`)
**Database:** `revocart_order_fulfillment`
**Status:** `IMPLEMENTED at source level (uncommitted)` — orders, reservation commit/release, deliveries/pickup shipments, partial and full item cancellation with M07 refund integration/retry, GST invoices/credit notes/debit notes/GST summary reports, order creation idempotency, and outbox-based notification events are implemented. External courier integration/tracking webhooks/labels, returns/exchanges/warranty, reviews, external e-invoicing/filing, and automatic refund on the plain full-order cancel endpoint remain `PLANNED` or `OPEN BUSINESS DECISION` (see §5).
**Verification:** source review 2026-12-17; M06 build/tests were not run in this docs-only pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Orders ERD](../architecture/05-service-erds.md#5-m06-orders--revocart_order_fulfillment) · [Buying Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#2-buying-cart-checkout-order-payment-and-fulfillment) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Own buyer orders, order item snapshots (including HSN/SAC and GST rate), order totals/discount/tax breakdown, status lifecycle/history, and cancellation (`IMPLEMENTED`).
- Buyer order lookup and own-order cancellation restricted to the owning customer (`IMPLEMENTED`).
- Admin order listing/detail/status management (`IMPLEMENTED`).
- Admin shipment creation/status progression for delivery and store pickup, with per-item quantities and courier/tracking capture (`IMPLEMENTED`); external courier APIs/tracking webhooks/labels are `PLANNED`.
- Partial and full item cancellation before dispatch, refund calculation, M07 refund calls with per-cancellation idempotency key, and admin refund retry (`IMPLEMENTED`).
- GST invoice issuance, cancellation, credit notes, debit notes, buyer invoice lookup, and GST summary reporting from local invoice/note data (`IMPLEMENTED`); external GST filing/e-invoicing is `PLANNED`.
- Internal order APIs for checkout/payment/reporting and order creation idempotency (`IMPLEMENTED`).
- Notification requests are written to `outbox_events` and relayed to Kafka topic `revocart.notifications.v1` (`IMPLEMENTED`); email/SMS provider delivery is outside M06.

---

## 2. Implemented APIs

### Buyer (`ROLE_BUYER`, `/api/v1/orders`; controller `@PreAuthorize("hasRole('BUYER')")`)
- `GET /` — own orders list (status/query/pagination).
- `GET /{id}` — own order detail (cross-customer returns 404).
- `POST /{id}/cancel` — cancel eligible own order (`PENDING_PAYMENT` or `CONFIRMED`); releases the linked M04 reservation; writes status history; does not call M07 automatically.
- `GET /{orderId}/shipments` — own order shipments.
- `POST /{orderId}/cancel-items` — partial/full item cancellation for an owned order before dispatch (`CONFIRMED` or `PACKED`, no dispatched/in-transit/delivered/picked-up shipment). Requires `items` and `reason`; attempts M07 refund when refund amount is positive.
- `GET /{orderId}/invoice` — own issued/cancelled GST invoice with items (404 when no invoice exists).

### Admin orders (`/api/v1/admin/orders`; `@PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")`)
- `GET` — list orders with filters/pagination.
- `GET /{id}` — order detail.
- `POST /{id}/status` — direct admin status update with history; allowed transitions: `PENDING_PAYMENT -> CANCELLED`, `CONFIRMED -> PACKED | CANCELLED`, `PACKED -> SHIPPED`, `SHIPPED -> DELIVERED`; target set `{CONFIRMED, PACKED, SHIPPED, DELIVERED, CANCELLED}`; cancelling releases the M04 reservation. This endpoint does not create a refund.

### Admin fulfillment, cancellations, invoices, GST (also `ORDER_READ`/`ORDER_CANCEL`/`RETURN_APPROVE`)
- Shipments: `GET /api/v1/admin/orders/{orderId}/shipments`; `POST /api/v1/admin/orders/{orderId}/shipments`; `POST /api/v1/admin/orders/shipments/{shipmentId}/status`.
  - Create shipment allowed for order `CONFIRMED` or `PACKED`; request has `storeId`, `fulfillmentType` (`DELIVERY`/`PICKUP`), `courierProvider`, `trackingNumber`, `shippingFee`, `subsidyAmount`, and `items` (`orderItemId`, `quantity`). Quantities are limited to unshipped and uncancelled quantities. Pickup requires `storeId` from request or order. Shipment reference is `RC-SHP...`; creation moves `CONFIRMED` order to `PACKED`.
  - Shipment status values: `PENDING`, `READY_FOR_PICKUP`, `PICKED_UP`, `DISPATCHED`, `IN_TRANSIT`, `DELIVERED`, `CANCELLED`. Allowed transitions: `PENDING -> READY_FOR_PICKUP | DISPATCHED | CANCELLED`; `READY_FOR_PICKUP -> PICKED_UP | CANCELLED`; `PICKED_UP -> DELIVERED`; `DISPATCHED -> IN_TRANSIT | DELIVERED`; `IN_TRANSIT -> DELIVERED`. Moving to `DISPATCHED`/`IN_TRANSIT` requires courier provider and tracking number. Updating shipment status can set `trackingUrl`, `manualTrackingNote`, `shippedAt`, `deliveredAt`. When all non-cancelled ordered quantities are delivered, the order becomes `DELIVERED`.
- Cancellations: `GET /api/v1/admin/orders/{orderId}/cancellations`; `POST /api/v1/admin/orders/{orderId}/cancel-items`; `POST /api/v1/admin/orders/cancellations/{cancellationId}/refund`.
  - Cancellation request requires `items` (`orderItemId`, `quantity`) and `reason`. Cancellation types: `PARTIAL`/`FULL`; statuses: `COMPLETED`, `REFUND_PENDING`, `REFUNDED`.
  - Refund amount is computed from cancelled item value after shared discount/tax allocations; shipping is included only for full cancellation. Order totals (subtotal, discount, tax, shipping, total) are updated; full cancellation sets order `CANCELLED` and releases the M04 reservation. Partial cancellation keeps order status.
  - If refund amount is positive, M06 calls M07 `POST /internal/v1/payments/refunds` with idempotency key `cancel:<cancellationId>`. Refund result `COMPLETED` sets cancellation `REFUNDED`; any other result or a failed call sets `REFUND_PENDING`. Admin retry endpoint re-attempts `REFUND_PENDING` refunds.
- Invoices: `POST /api/v1/admin/orders/{orderId}/invoice`; `GET /api/v1/admin/orders/{orderId}/invoice`; `GET /api/v1/admin/invoices?status=&page=&size=`; `GET /api/v1/admin/invoices/{invoiceId}`; `POST /api/v1/admin/invoices/{invoiceId}/cancel`.
  - One invoice per order; blocked for `PENDING_PAYMENT`/`CANCELLED` and when no order items exist. Reads active seller GST registration from M05 internal endpoint and snapshots seller details, buyer delivery/shipping details, subtotal, discount, taxable value, CGST/SGST/IGST, shipping, final payable, and currency. Invoice items snapshot HSN/SAC, quantity, pricing, discount, taxable value, GST rate, tax split, and line total. Statuses: `ISSUED`/`CANCELLED`.
  - Invoice cancel requires a reason and is blocked when credit/debit notes exist. Credit/debit notes: `POST /api/v1/admin/invoices/{invoiceId}/credit-notes`; `POST /api/v1/admin/invoices/{invoiceId}/debit-notes`. Note request fields: amount, CGST/SGST/IGST amounts, reason; requires `ISSUED` invoice; credit note is capped by remaining invoice value. Note numbers append `-CN`/`-DN` to the configured invoice prefix.
- GST report: `GET /api/v1/admin/gst/reports/summary?from=&to=` — returns totals from issued invoices in range plus credit/debit note totals and net totals. Internal endpoint: `GET /internal/v1/gst/reports/summary?from=&to=` protected by `X-Internal-Token`.

### Internal (`/internal/v1/orders`, `X-Internal-Token` constant-time)
- `POST /` — create order from checkout; optional `Idempotency-Key` header. Accepts `userId`, `reservationReference`, order items (with `hsnSac`, `gstRate`), subtotal, shipping fee, total, discount/coupon discount, tax/CGST/SGST/IGST, coupon code, fulfillment mode/store id, currency, shipping address. Creates order in `PENDING_PAYMENT` with order items, history "Order placed.", and records idempotency row when key is supplied.
- `GET /{id}` — order lookup.
- `POST /{id}/payment-confirmed` — confirm order from payment service (`PENDING_PAYMENT -> CONFIRMED`; commits M04 reservation; idempotent for already `CONFIRMED`/`PACKED`/`SHIPPED`/`DELIVERED`; enqueues `ORDER_CONFIRMED` notification).
- `POST /{id}/cancel` — internal cancellation (for example payment failure); allowed `PENDING_PAYMENT`/`CONFIRMED`; releases reservation and writes history.
- `GET /stats` — order stats for reporting.
- `GET /internal/v1/gst/reports/summary` — GST report for internal callers.

**Gateway:** `/api/v1/orders/**` and `/api/v1/admin/orders/**` routes are implemented. `/api/v1/webhooks/fulfillment/**` is still permitted without a handler (`PLANNED`); no courier tracking webhook endpoint exists.

---

## 3. Data & Integration

- **Schema totals:** 6 Flyway migrations and 13 tables.
  - V2 `orders.sql`: `orders`, `order_items`, `order_status_history`.
  - V3 `order_inventory_reservations.sql`: `orders.reservation_reference` with partial unique index.
  - V4 `fulfillment_partial_cancel_gst_invoices.sql`: adds `orders` discount/coupon/tax/CGST/SGST/IGST/coupon_code/fulfillment_mode/store_id and `order_items` hsn_sac/gst_rate; creates `order_shipments`, `order_shipment_items`, `order_cancellations`, `order_cancellation_items`, `gst_invoices`, `gst_invoice_items`, `gst_credit_notes`, `gst_debit_notes`.
  - V5 `order_idempotency.sql`: creates `order_idempotency` with unique `(user_id, idempotency_key)`, `request_hash`, status `IN_PROGRESS`/`COMPLETED`/`FAILED`, `order_id`.
  - V6 `outbox_events.sql`: creates `outbox_events` (`PENDING`/`PUBLISHED`/`FAILED`, retry fields).
- Order snapshots are stored in `order_items`; there is no separate checkout snapshot table in M05. Status values are service-enforced strings; shipment and cancellation status values are also service-enforced.
- **Order idempotency:** internal order create with `Idempotency-Key` uses `order_idempotency`. Completed key with the same request hash replays the existing order; a different request hash returns `409 IDEMPOTENCY_KEY_REUSED`; an in-progress key returns `409 ORDER_IN_PROGRESS`; a failed row allows retry. M05 checkout also has its own checkout idempotency ledger and forwards the key.
- **Inventory integration:** `InventoryInternalClient` commits/releases the M04 reservation by reference. M04 remains authoritative. Commit occurs on payment confirmation; release occurs on eligible cancellation/full cancellation.
- **Payment integration:** `PaymentInternalClient` calls M07 `POST /internal/v1/payments/refunds` with `orderId`, amount, reason, idempotency key `cancel:<cancellationId>`, and actor id; it has configured connect/read timeouts. M07 owns COD/Razorpay payment records and refund execution. M07 calls M06 payment-confirmed/cancel endpoints; those calls remain synchronous HTTP.
- **Outbox/notifications:** `NotificationInternalClient` enqueues `NotificationRequested` into `outbox_events` (topic `revocart.notifications.v1`). `OutboxRelayScheduler` claims due events and publishes them to Kafka; successful events become `PUBLISHED`, failures move to `FAILED`/retry per outbox fields. Relay can be disabled by config `revocart.orderfulfillment.outbox.relay-enabled=false`; it is enabled by default.
- **Consistency caveats:** inventory commit/release and payment refund calls are synchronous inside local order transactions. There is no distributed transaction. Refund failures are absorbed as `REFUND_PENDING` and require admin retry. The plain buyer/admin full-order cancellation endpoints do not automatically call M07; automatic refund is performed by the item-cancellation flow.

---

## 4. Security

- Buyer order/fulfillment methods require `ROLE_BUYER` and owner checks in service/repository (`order.user_id == jwt subject`; mismatch returns 404).
- Admin order and fulfillment/invoice/GST endpoints require any authority `ORDER_READ`, `ORDER_CANCEL`, or `RETURN_APPROVE` (`hasAnyAuthority`); controller-level guard, not role-only. This applies to `AdminOrderController` and `FulfillmentController` admin methods.
- Internal endpoints validate `X-Internal-Token` with constant-time comparison.
- Webhook route `/api/v1/webhooks/fulfillment/**` has no handler and no signature verification (`PLANNED`).
- Order creation idempotency is tenant/user-scoped by `(user_id, idempotency_key)`; keys are client-supplied via `Idempotency-Key`.

---

## 5. Limitations / Open Business Decisions

- **Courier provider integration (`PLANNED`, OD-10):** M06 stores courier provider/tracking number/tracking URL/manual note and requires provider+tracking before dispatch, but there is no external courier API, label generation, automatic tracking updates, or courier tracking webhook handler.
- **Returns/exchange/warranty/reviews (`PLANNED`, OD-10):** no returns/exchange/warranty workflow or delivered-order reviews in M06. `RETURN_APPROVE` authority exists but no return endpoints exist yet.
- **External e-invoicing/GST filing (`PLANNED`):** GST invoices, credit/debit notes, numbering sequences, and summary reports are implemented locally; GST portal/e-invoicing filing and external accounting sync are not implemented.
- **Plain full-order cancellation/refund policy (`OPEN BUSINESS DECISION`, OD-07):** buyer `POST /api/v1/orders/{id}/cancel` and admin status `CANCELLED` release inventory but do not call M07 for a refund. Refund automation exists only in `cancel-items` (partial/full item cancellation) and admin retry. Whether internal/admin cancellation of paid orders should auto-refund is open.
- **COD (`IMPLEMENTED` via M07/M06; open policy):** COD payment confirmation flows through the same payment-confirmed endpoint; COD eligibility/limits, collection, and remittance rules remain outside M06.
- **Outbox scope:** outbox currently carries notification requests only; inventory and payment calls remain synchronous HTTP without distributed transaction or outbox for those commands.
- **Tests/runtime:** M06 build/tests were not run in this docs-only pass. Prior historical tests are not re-verified here.
