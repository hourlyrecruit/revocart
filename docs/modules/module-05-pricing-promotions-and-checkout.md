# Module 05 - Pricing, Promotions & Cart/Checkout

**Service:** `services/revocart-pricing-checkout-service` (`revocart-pricing-checkout-service`, port `8085`)
**Database:** `revocart_pricing_checkout`
**Status:** `PARTIALLY IMPLEMENTED` — cart/checkout-preview/order-orchestration baseline and M04 authoritative availability/reservation integration are implemented at source level (uncommitted). Promotions/coupons, dynamic pricing, tax/shipping rules, delivery/pickup/COD and checkout idempotency are `PLANNED`.
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Pricing/Checkout ERD](../architecture/05-service-erds.md#4-m05-pricingcheckout--revocart_pricing_checkout) · [Buying Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#2-buying-cart-checkout-order-payment-and-fulfillment) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Buyer shopping cart management and checkout preview (`IMPLEMENTED`).
- Checkout order placement orchestration: validate cart/products, obtain authoritative availability/reserve stock via M04, compute totals, create order through orders internal API with a reservation reference, clear cart (`IMPLEMENTED` source; no catalog stock decrement).
- No partner/seller pricing, multi-vendor splitting, or seller offers exist; RevoCart is the single retailer (`IMPLEMENTED` model).
- **Expanded scope not implemented:** coupons/discounts/cashback/promotions, dynamic pricing rules, tax calculation, delivery vs pickup selection, COD, shipping zones/rates/subsidies/serviceability, checkout idempotency keys (`PLANNED`, OD-07/OD-10/OD-13). No admin pricing/promotions endpoints exist despite gateway route placeholders.

---

## 2. Implemented APIs

### Buyer (`ROLE_BUYER`, `/api/v1`; controller `@PreAuthorize("hasRole('BUYER')")`)
- `GET /carts` — current user's cart with line items/totals
- `POST /carts/items` — add item (`productId`, `quantity` 1–20; validates active product via catalog internal lookup and authoritative available units via M04; rejects over-stock with conflict)
- `PATCH /carts/items/{itemId}` — update quantity (1–20; M04 availability check)
- `DELETE /carts/items/{itemId}` — remove item
- `DELETE /carts` — clear cart
- `GET /checkout/preview` — totals/availability preview
- `POST /checkout/orders` — place order from cart (creates M04 reservation, creates order via orders internal `POST /internal/v1/orders` with `reservationReference`, clears cart; releases the reservation if order creation fails)
- Ownership: carts/order results scoped by authenticated JWT subject (`customer_id` unique in `carts`). `ADMIN` has no cart/checkout operations (`BUYER` method guard).
- Security config permits public GET `/api/v1/pricing/products/**` (placeholder matcher; no controller implemented) and requires authentication otherwise. Gateway routes `/api/v1/pricing/**`, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**` are `CONFIGURED ONLY` with no handlers.

---

## 3. Data & Integration

- **V2 `cart_and_checkout.sql` owns only two tables: `carts` and `cart_items`. Reservations are owned by M04 (`inventory_reservations`); M05 stores no reservation table.** There are no checkout-session records, order-snapshot tables, coupon tables, or pricing tables. Order item snapshots live in M06 `order_items`. Schema details: see [ERD](../architecture/05-service-erds.md#4-m05-pricingcheckout--revocart_pricing_checkout).
- Calls catalog internal `GET /internal/v1/catalog/products/{id}` for active product/price lookup and M04 internal availability/reservation endpoints. There is no catalog stock adjustment call; checkout no longer decrements or restores catalog stock.
- Checkout reservation request: `reservationReference` (`CHK-...`), `referenceType=CHECKOUT`, `customerId`, and line items (`catalogProductId`, `quantity`). M04 generates the expiry from `revocart.inventory.reservation-ttl`. Order creation receives the same reference; cancellation/payment commit occur in M06.
- `CartCheckoutService` reads configured shipping fee (`revocart.pricing.shipping-fee`, default `0`); no shipping rules/pickup/COD/tax/discount engine exists.
- Prices come from RevoCart catalog product price (cart items denormalize sku/name/brand/image/product_type/unit_price/currency/quantity); promotions/coupons not implemented.
- Internal `RestClient` calls send `X-Internal-Token`; no configured timeouts/retries/circuit breakers; calls happen within transactional methods (consistency risk, see `03` §3.1/§4).
- **Checkout flow:** preview/validate cart → request M04 availability at add/update → create M04 reservation → create order (`PENDING_PAYMENT`, reservation reference) via orders internal API → clear cart; release reservation on order-create failure. Concurrency is guarded by M04 row locking; exact reservation TTL and payment-failure policy remain configurable/pending.

---

## 4. Security

- `CartController` enforces `hasRole('BUYER')` on all buyer cart/checkout methods; gateway route `ADMIN`/`BUYER` group is narrowed by service method guard; `ADMIN` is denied customer methods.
- Ownership via JWT subject for cart lookup/mutations (cart entity keyed by `customer_id`); no cross-customer access.
- No fine-grained permission checks (role-only). Internal token checked by target services; this service exposes no inbound internal controller.
- `POST /checkout/orders` has no client idempotency key; duplicate retries can create duplicate orders. The generated reservation reference makes the M04 reservation call idempotent only while that capability exists, but order creation is not idempotent (`OPEN BUSINESS DECISION` OD-13).

---

## 5. Limitations / Open Business Decisions

- **OD-07 (`OPEN BUSINESS DECISION`):** payment methods/COD policy at checkout, Razorpay integration flow, refunds on cancellation, payment idempotency.
- **OD-08 (direction approved; runtime `NOT VERIFIED`):** M04 availability/reservations are enforced at source. Pending: exact reservation TTL, payment-failure/late-payment rules, store routing/serviceability, and checkout idempotency (also OD-13). Remote calls still run inside the local DB transaction.
- **OD-10 (`OPEN BUSINESS DECISION`):** promotions/coupons/cashback rules, tax/GST calculation, shipping zones/rates/subsidies/serviceability, delivery vs pickup, shipping address/pincode validation.
- **OD-11 / OD-13 (`OPEN BUSINESS DECISION`):** dynamic pricing/variants/attributes integration, standard API error/success contract, checkout idempotency keys, malformed query/validation handling, tests/CI for checkout flow.
- Missing multi-currency pricing rules beyond product currency (all seed products INR).
- **Status:** `PARTIALLY IMPLEMENTED`; fresh execution **`NOT VERIFIED`**. Prior audit: checkout tests (3) passed historically; no runtime checkout smoke evidence for all paths in this pass.
