# RevoCart Pricing, Promotions & Checkout Service (M05)

Spring Boot 4.1.3 / Java 25 service for buyer-facing retail prices, promotions,
buyer carts, and checkout coordination. PostgreSQL is authoritative; amounts use
`BigDecimal` and currency defaults to INR. Buyer identity is taken only from the
verified JWT `userId`, `user_id`, or UUID `sub` claim.

## API

| Method | Path | Access |
|---|---|---|
| GET | `/api/v1/pricing/products/{productId}` | Public |
| PUT | `/api/v1/admin/pricing/products/{productId}` | `ROLE_ADMIN` + `PRICING_WRITE` |
| POST | `/api/v1/admin/promotions` | `ROLE_ADMIN` + `PROMO_WRITE`, `Idempotency-Key` required |
| GET | `/api/v1/carts/me` | `ROLE_BUYER` |
| POST | `/api/v1/carts/me/items` | `ROLE_BUYER` |
| PUT | `/api/v1/carts/me/items/{productId}` | `ROLE_BUYER` |
| DELETE | `/api/v1/carts/me/items/{productId}` | `ROLE_BUYER` |
| POST | `/api/v1/checkout/preview` | `ROLE_BUYER` |
| POST | `/api/v1/checkout/confirm` | `ROLE_BUYER`, `Idempotency-Key` required |

Cart and checkout requests do not accept prices or totals. Active retail prices,
campaigns, eligible coupon usage limits, tax, shipping, and payable totals are
evaluated server-side. Coupon usage is reserved under a database row lock and
uniqueness guard. Payment event IDs are persisted for consumer deduplication;
capture finalizes coupon use and clears the cart, while payment failure releases
the reservation. Price/promotion changes and checkout completion use a local
transactional outbox.

## Configuration and integration status

Set `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_USER`, and `POSTGRES_PASSWORD`.
Peer base URLs are `CATALOG_SERVICE_URL`, `INVENTORY_SERVICE_URL`,
`ORDER_SERVICE_URL`, and `PAYMENT_SERVICE_URL`; calls have bounded connect/read
timeouts (`PEER_CONNECT_TIMEOUT_MS`, `PEER_READ_TIMEOUT_MS`). Blank URLs fail
closed: cart additions/checkout validation require M03, and confirm requires
M04, M06, and M07. Adapter routes/payloads are explicitly provisional pending
peer contract approval; this service does not simulate successful providers.
The provisional compensation calls release an inventory reservation or cancel
a pending order when a peer definitively rejects a later saga step.
Configure internal service authentication before deploying across trust
boundaries; no service-to-service credential scheme has been approved.

Tax is currently a configurable percentage on discounted merchandise
(`CHECKOUT_TAX_RATE_PERCENT`, default `0`) and shipping is a configurable flat
fee (`CHECKOUT_SHIPPING_FEE`, default `0.00`). Tax/GST treatment and carrier
policy remain unapproved; these defaults are not a production tax or shipping
policy.

Payment events are consumed from `PAYMENT_STATUS_TOPIC` (default
`revocart.payment.status.v1`) using the documented envelope and
`payload.orderId`. Outbox messages are relayed at the configured polling
interval. Configure Kafka via `KAFKA_BOOTSTRAP_SERVERS`.

Run targeted tests from the repository root:

```powershell
.\mvnw.cmd -pl services\revocart-pricing-checkout-service test
```

Checkout sessions intentionally remain in a processing state after ambiguous
downstream timeouts. Stable per-step idempotency keys prevent duplicate peer
commands on retries; operations reconciliation is required to resolve an
uncertain peer outcome rather than falsely reporting success.
