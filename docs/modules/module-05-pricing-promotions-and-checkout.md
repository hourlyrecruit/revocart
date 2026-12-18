# Module 05 - Pricing, Promotions & Cart/Checkout

**Service:** `services/revocart-pricing-checkout-service` (`revocart-pricing-checkout-service`, port `8085`)
**Database:** `revocart_pricing_checkout`
**Status:** `IMPLEMENTED at source level (uncommitted)` — cart/checkout, M04 availability/reservations, coupons, automatic promotions, tax/GST calculation, GST registration, shipping zones/rates/subsidies/serviceability, delivery/pickup selection, and checkout idempotency are implemented. External courier provider integration, e-invoicing/GST filing, COD eligibility rules, and full variant/dynamic-pricing integration remain `PLANNED` (see §5).
**Verification:** source review 2026-12-17; M05 build/tests were not run in this docs-only pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Pricing/Checkout ERD](../architecture/05-service-erds.md#4-m05-pricingcheckout--revocart_pricing_checkout) · [Buying Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#2-buying-cart-checkout-order-payment-and-fulfillment) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Buyer cart management and checkout preview with coupon, tax/GST, shipping, and delivery/pickup calculation (`IMPLEMENTED`).
- Checkout order placement orchestration: validate cart/products, price the cart, reserve stock via M04, create the order through M06 internal API with a reservation reference, clear the cart, and release/cancel on failure (`IMPLEMENTED`).
- Coupons, automatic promotion rules, tax/GST configuration, GST seller registration, shipping zones/rates, and admin pricing/promotions APIs (`IMPLEMENTED`).
- Checkout idempotency using `Idempotency-Key` and `checkout_idempotency` (`IMPLEMENTED`); the same key is forwarded to M06 order creation.
- RevoCart is the single retailer. Partner/seller pricing, multi-vendor splitting, and seller offers do not exist.
- Payment execution is owned by M07. Checkout accepts an optional `paymentMethod` field (part of the request hash); COD and other payment methods are validated/processed in M07. COD orders are supported end to end with M06/M07.

---

## 2. Implemented APIs

### Buyer (`ROLE_BUYER`, `/api/v1`; controller `@PreAuthorize("hasRole('BUYER')")`)
- `GET /carts` — current user's cart with line items/totals.
- `POST /carts/items` — add item (`productId`, `quantity` 1–20; validates active product via catalog internal lookup and authoritative available units via M04; rejects over-stock with conflict).
- `PATCH /carts/items/{itemId}` — update quantity (1–20; M04 availability check).
- `DELETE /carts/items/{itemId}` — remove item.
- `DELETE /carts` — clear cart.
- `GET /checkout/preview` — totals/availability preview with optional query parameters `couponCode`, `fulfillmentMode` (`DELIVERY`/`PICKUP`), `storeId`, `state`, `city`, `pincode`.
- `POST /checkout/orders` — place order from cart. Optional `Idempotency-Key` header. Request fields: `shippingAddress`, `couponCode`, `fulfillmentMode` (`DELIVERY` or `PICKUP`, default `DELIVERY`), `storeId`, `paymentMethod`, `pickupContactName`, `pickupContactPhone`. `DELIVERY` requires a valid shipping address; `PICKUP` requires `storeId`.

### Admin pricing/promotions (`PRICING_WRITE` or `PROMO_WRITE`; controller `@PreAuthorize("hasAnyAuthority('PRICING_WRITE', 'PROMO_WRITE')")`)
- `GET /api/v1/admin/pricing/tax-configurations` — list product/category tax rates.
- `POST /api/v1/admin/pricing/tax-configurations` — create/update HSN/SAC and GST rate for product or category.
- `PATCH /api/v1/admin/pricing/tax-configurations/{id}/active` — enable/disable a tax configuration.
- `GET /api/v1/admin/pricing/gst-configuration` — get seller GST registration.
- `PUT /api/v1/admin/pricing/gst-configuration` — save seller GST registration (legal business name/address, GSTIN, state/code, invoice series prefix).
- `GET /api/v1/admin/promotions/coupons`; `POST /api/v1/admin/promotions/coupons`; `PATCH /api/v1/admin/promotions/coupons/{id}/active` — list/create/toggle coupons.
- `GET /api/v1/admin/promotions/rules`; `POST /api/v1/admin/promotions/rules`; `PATCH /api/v1/admin/promotions/rules/{id}/active` — list/create/toggle automatic promotion rules.
- `GET /api/v1/admin/pricing/shipping-zones`; `POST /api/v1/admin/pricing/shipping-zones` — list/create shipping zones (country/state/city/pincode prefix).
- `GET /api/v1/admin/pricing/shipping-rates?zoneId=`; `POST /api/v1/admin/pricing/shipping-rates` — list/create rates for a zone (`FIXED` or `COURIER`, base rate, free-shipping threshold, subsidy type/value, ETA days).

### Public / internal pricing
- `POST /api/v1/pricing/shipping/quote` (`BUYER` or `ADMIN`) — quote shipping options for `pincode`, `city`, `state`, `subtotal`.
- `GET /api/v1/pricing/gst-configuration` — public active GST registration details.
- `GET /internal/v1/pricing/gst-configuration` — internal GST registration lookup, protected by `X-Internal-Token`.
- `GET /internal/v1/pricing/tax-configurations` — internal tax configuration list, protected by `X-Internal-Token`.
- Gateway routes `/api/v1/pricing/**`, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**` now have matching handlers in `PricingController`.

---

## 3. Data & Integration

- **Schema totals:** 3 Flyway migrations and 10 tables. V2 owns `carts` and `cart_items`; V3 adds `cart_items.category_id`, `variant_id`, `hsn_sac` and creates `tax_configurations`, `gst_registration`, `coupons`, `coupon_redemptions`, `promotion_rules`, `shipping_zones`, `shipping_rates`, `checkout_idempotency`. Reservations remain owned by M04; M05 has no reservation table.
- **Promotions:** active promotion rules apply automatically per line by product/category, priority, minimum quantity, and active date window. Discount type is `PERCENT` or `FIXED` with optional max discount. The best applicable active promotion is used before coupon allocation.
- **Coupons:** coupon fields include code, discount type/value, max discount, minimum order, product/category applicability, start/end window, total usage limit, and per-user limit. Validation checks active status, window, minimum order value, applicable items, and per-user/total limits (counting `RESERVED` and `CONFIRMED` redemptions). Checkout reserves the coupon against the checkout reference, confirms it with the created order id, and cancels it on failure. Redemption statuses: `RESERVED`, `CONFIRMED`, `CANCELLED`.
- **Discount allocation and tax:** promotion discounts apply per line. Coupon discount is allocated across eligible lines after promotion discount. GST applies per line on the discounted taxable amount using the active product-specific tax configuration, falling back to category configuration; missing tax configuration fails pricing. `gst_registration` must be active for delivery pricing. Intra-state supply (buyer state equals seller state) splits tax into CGST/SGST; inter-state supply uses IGST. Missing buyer state is treated as intra-state.
- **Shipping:** delivery shipping quote matches active zones by pincode prefix/city/state and picks the cheapest active rate option. Rates support free-shipping threshold, `NONE`/`PARTIAL`/`FULL` subsidy, `FIXED`/`COURIER` rate type, courier provider label, and ETA days. If zones exist but no zone matches or no active rate exists, quote fails with `SHIPPING_NOT_SERVICEABLE`. If no active zones exist, quote returns a flat zero-fee option with 1–5 day ETA. `PICKUP` does not charge shipping.
- **Checkout flow:** preview/validate cart → price cart (promotions, coupon, tax/GST, shipping) → create M04 reservation (`CHK-...`, `referenceType=CHECKOUT`, items `catalogProductId`/`quantity`; includes `storeId` for pickup) → reserve coupon → create order via M06 `POST /internal/v1/orders` with `Idempotency-Key` and order fields including subtotal, shipping fee, total, discount/coupon discount, tax and CGST/SGST/IGST amounts, coupon code, fulfillment mode, store id, currency, shipping address, and per-item HSN/SAC and GST rate → confirm coupon → clear cart. Failure before order creation releases the M04 reservation, cancels the coupon, and marks idempotency failed.
- **Checkout idempotency:** `checkout_idempotency` has unique `(user_id, idempotency_key)`, `request_hash`, status `IN_PROGRESS`/`COMPLETED`/`FAILED`, `order_id`, and `response_payload`. A completed retry replays the stored response; an in-progress retry returns `409 CHECKOUT_IN_PROGRESS`; a failed attempt can be retried.
- **Integrations:** catalog internal product lookup; M04 availability/reservation/commit/release (commit happens in M06 on payment confirmation); M06 internal order creation/payment confirmation/cancellation. Internal `RestClient` calls send `X-Internal-Token`. Calls remain synchronous inside local transactional methods; no outbox exists in M05.

---

## 4. Security

- Buyer cart/checkout methods require `ROLE_BUYER`; ownership is scoped by JWT subject (`customer_id` unique in `carts`). `ADMIN` cannot use buyer cart/checkout endpoints.
- Admin pricing/promotions endpoints require authority `PRICING_WRITE` or `PROMO_WRITE` (not role-only). They cover tax configurations, GST registration, coupons, promotion rules, shipping zones, and shipping rates.
- Shipping quote allows `BUYER` or `ADMIN`; public GST configuration requires no auth. Internal pricing endpoints validate `X-Internal-Token` with a constant-time comparison and reject missing/invalid tokens with `403 INTERNAL_TOKEN_INVALID`.
- `POST /checkout/orders` supports `Idempotency-Key`; duplicate retries are handled by the M05 checkout ledger and also forwarded to M06 order creation.

---

## 5. Limitations / Open Business Decisions

- **Courier provider integration (`PLANNED`):** shipping rates can store `COURIER` type/provider labels, but there is no external courier API, real-time rate fetch, label generation, or tracking webhook. Tracking is manual in M06.
- **External e-invoicing/GST filing (`PLANNED`):** M05 stores seller GST registration and tax rates. GST invoices/notes/reports are local records in M06; external GST portal/e-invoicing integration is not implemented.
- **COD (`IMPLEMENTED` via M06/M07; open policy):** COD payments are handled in M07 (`PENDING_COD` until confirmed). COD eligibility/limits, collection, and remittance rules are not enforced in M05 checkout.
- **Pricing variants/dynamic pricing (`PLANNED`):** `cart_items.variant_id` exists, but cart add/update APIs take only `productId` and pricing does not resolve variant/attribute pricing. Dynamic pricing rules beyond automatic promotion rules are not implemented.
- **Multi-currency (`PLANNED`):** prices use the product currency; seed products are INR. No multi-currency checkout conversion rules.
- **Payment/refund rules (`OPEN BUSINESS DECISION` OD-07):** paid-order refunds are executed in M06 cancellation flow through M07 (`POST /internal/v1/payments/refunds`). Checkout itself does not create payments or validate payment method eligibility.
- **Resilience/runtime:** M05 calls M04/M06/catalog synchronously inside transactions; timeouts/retries/circuit breakers are not defined on all M05 clients. M05 build/tests were not run in this docs-only pass.
