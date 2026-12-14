# Module 05 — Pricing, Promotions & Cart/Checkout

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 2 (Pricing & Promotions) / Phase 3 (Cart & Checkout)  
**Reconciled Proposed Service(s):** #7 Pricing and Promotion Service + #8 Cart and Checkout Service (`revocart-pricing-checkout-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 05 manages pre-order retail pricing and buyer purchase initiation across two separated sub-domains:
1. **Pricing and Promotion Sub-Domain (#7):** RevoCart buyer-facing retail prices, price rules, promotional campaigns, coupon codes, cashback rules, eligibility/usage-limit validation, duplicate-redemption protection, and price/promotion audit history.
2. **Cart and Checkout Sub-Domain (#8):** Buyer shopping cart, item/quantity validation, checkout initiation, delivery address & delivery-option coordination, price/tax/fee/promotion evaluation, inventory reservation coordination with M04, and checkout idempotency/expiry.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module | Interaction Purpose |
|---|---|---|
| **Upstream** | **M03** Product Catalog | Synchronous validation that cart/checkout items are `PUBLISHED` (`NEW` or `REFURBISHED`) |
| **Upstream** | **M04** Inventory | Synchronous availability checks and checkout stock reservation (`Idempotency-Key` + TTL) |
| **Downstream** | **M06** Order Management | Creates `PENDING_PAYMENT` order with immutable price/promotion snapshot during checkout confirm |
| **Downstream** | **M07** Payment | Initiates payment intent during checkout confirm |
| **Downstream (Async)** | **M03** Search & **M10** Analytics | Consumes `PriceOrPromotionChanged` to refresh search display prices and analytics |
| **Cache** | **Redis** | Optional short-lived cart/checkout coordination and active-price read cache |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **No Partner Supply Cost Ownership:** Partner acquisition prices belong to **M02 Procurement**. M05 owns only RevoCart customer-facing retail prices.
2. **Cart Is Not an Order:** Cart/checkout records are pre-order coordination state; **M06 Order Management** owns the final order lifecycle.
3. **No Payment Execution:** **M07 Payment** owns payment gateway intents, authorization, capture, and webhooks.
4. **No Authoritative Stock State:** **M04 Inventory** owns physical stock and reservations.

---

## 2. Domain Model & State Transitions

### 2.1 Checkout Session State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> INITIATED: Buyer starts checkout
    INITIATED --> RESERVING_INVENTORY: Prices & coupons validated
    RESERVING_INVENTORY --> AWAITING_PAYMENT: Stock reserved + Order & Payment intent created
    RESERVING_INVENTORY --> FAILED: Stock unavailable or validation failed
    AWAITING_PAYMENT --> COMPLETED: PaymentConfirmed / Checkout finalized
    AWAITING_PAYMENT --> EXPIRED: Checkout TTL expired before payment
    AWAITING_PAYMENT --> CANCELLED: Buyer aborts checkout
```

### 2.2 Coupon Redemption Guard

Coupon redemption uses atomic database tracking (`coupon_redemptions` with unique/count guard per user/order) so concurrent checkout retries cannot exceed campaign or per-buyer limits.

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

*Sub-domain separation: `pricing_*` / `promotion_*` tables and `cart_*` / `checkout_*` tables maintain zero cross-sub-domain SQL foreign keys.*

### 3.1 ER Diagram

```mermaid
erDiagram
    retail_prices ||--o{ price_audit_logs : "audited"
    promotions ||--o{ coupons : "defines"
    coupons ||--o{ coupon_redemptions : "tracks"

    carts ||--o{ cart_items : "contains"
    checkout_sessions ||--o{ checkout_line_snapshots : "locks"

    retail_prices {
        uuid id PK
        uuid product_id
        numeric base_mrp
        numeric selling_price
        varchar currency
        timestamptz effective_from
        timestamptz effective_to
    }
    promotions {
        uuid id PK
        varchar code_or_campaign
        varchar promo_type
        varchar discount_type
        numeric discount_value
        int max_total_uses
        int max_uses_per_buyer
        boolean active
        timestamptz starts_at
        timestamptz ends_at
    }
    checkout_sessions {
        uuid id PK
        uuid buyer_id
        uuid cart_id
        varchar idempotency_key UK
        uuid inventory_reservation_id
        uuid order_id
        uuid payment_intent_id
        varchar status
        numeric grand_total
        timestamptz expires_at
    }
```

### 3.2 Key Tables

| Sub-Domain | Table | Key Columns & Constraints |
|---|---|---|
| **Pricing** | `retail_prices` | `id UUID PK`, `product_id UUID NOT NULL`, `base_mrp NUMERIC(12,2)`, `selling_price NUMERIC(12,2) NOT NULL`, `currency VARCHAR(3) NOT NULL`, `effective_from`, `effective_to`, `version BIGINT` |
| **Pricing** | `promotions`, `coupons`, `coupon_redemptions` | Campaign rules, coupon codes (`UNIQUE`), usage caps, `coupon_redemptions(coupon_id, buyer_id, checkout_id, status)` (`RESERVED`, `REDEEMED`, `RELEASED`). |
| **Pricing** | `price_audit_logs` | Immutable record of every admin retail price or promotion modification. |
| **Cart/Checkout** | `carts` & `cart_items` | `carts(id UUID PK, buyer_id UUID NULL, guest_token_hash VARCHAR NULL, status)`, `cart_items(id, cart_id FK, product_id UUID, quantity INT > 0)` |
| **Cart/Checkout** | `checkout_sessions` & `checkout_line_snapshots` | Immutable snapshot of validated unit prices, discounts, tax/fee breakdown (`OPEN DECISION`), delivery option, `inventory_reservation_id`, `order_id`, `payment_intent_id`, `expires_at`. |
| **Infra** | `outbox_events` & `processed_events` | Messaging reliability tables. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_pricing_and_promotions.sql` — Retail prices, promotions, coupons, redemptions, audit logs.
- `V2__init_cart_and_checkout.sql` — Carts, cart items, checkout sessions, snapshots.
- `V3__init_outbox_and_processed_events.sql` — Outbox and consumer deduplication.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `GET` | `/api/v1/pricing/products/{productId}` | Public | No | Get active retail price and applicable public campaign discounts. |
| `PUT` | `/api/v1/admin/pricing/products/{productId}` | `ADMIN` (`PRICING_WRITE`) | No | Set/update RevoCart retail price (audited). |
| `POST` | `/api/v1/admin/promotions` | `ADMIN` (`PROMO_WRITE`) | `Idempotency-Key` | Create promotional campaign / coupon / cashback rule. |
| `GET` | `/api/v1/carts/me` | `BUYER` | No | Retrieve buyer cart with live evaluated prices & stock hints. |
| `POST` | `/api/v1/carts/me/items` | `BUYER` | No | Add or increment product in cart (validates published status via M03). |
| `POST` | `/api/v1/checkout/preview` | `BUYER` | No | Validate cart, address, delivery fee, coupon code, and calculate payable total without reserving stock. |
| `POST` | `/api/v1/checkout/confirm` | `BUYER` | **`Idempotency-Key` Required** | Execute checkout Saga start: price/coupon lock → M04 stock reservation → M06 order creation → M07 payment intent. |

### 4.2 Key DTO (`PROPOSED — REQUIRES APPROVAL`)

**`CheckoutConfirmResponse`:**
```json
{
  "checkoutId": "0193f201-...",
  "orderId": "0193f205-...",
  "paymentIntentId": "0193f209-...",
  "gatewayOrderRef": "order_Rzp123456",
  "status": "AWAITING_PAYMENT",
  "pricingSummary": {
    "subtotal": 45000.00,
    "discountTotal": 2000.00,
    "taxTotal": 0.00,
    "shippingFee": 0.00,
    "grandTotal": 43000.00,
    "currency": "INR"
  },
  "expiresAt": "2026-12-14T11:35:00Z"
}
```

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `PriceOrPromotionChanged` (`revocart.pricing.updated.v1`) -> M03 (Search display price), M10.
  - `CheckoutCompleted` / `CheckoutExpired` (`revocart.checkout.lifecycle.v1` `PROPOSED`) -> M10.
- **Events Consumed:**
  - `OrderCancelled` / `PaymentFailed` (from M06/M07) -> Releases reserved coupon redemption (`RESERVED` -> `RELEASED`).
  - `PaymentCaptured` (from M07) -> Marks `checkout_sessions` `COMPLETED`, clears buyer cart, finalizes coupon redemption (`REDEEMED`) & cashback accrual trigger (`OPEN DECISION`).

---

## 6. Security, Caching & Failure Recovery

- **Tamper-Proof Pricing:** Checkout **never** trusts client-supplied unit prices, discounts, or totals; all totals are recomputed server-side from M05 `retail_prices` and `promotions`.
- **Guest Cart Policy:** `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` whether anonymous guest carts are supported before `BUYER` login or cart requires authenticated `BUYER`.
- **Idempotent Checkout:** Repeated `POST /api/v1/checkout/confirm` with the same `Idempotency-Key` returns the existing `checkoutId`, `orderId`, and `paymentIntentId` without creating duplicate reservations or orders.

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Coupon redemption concurrency test: 5 simultaneous checkouts with single-use coupon -> strictly 1 succeeds, 4 fail with `409 Conflict` / `400`.
- Checkout retry with identical `Idempotency-Key` does not reserve stock twice or create two orders.
- Checkout fails cleanly (`409`) if M04 stock reservation fails; coupon lock is rolled back.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Tax / GST & Fee Engine | Exact GST calculation rules (tax-inclusive vs. tax-exclusive retail pricing, HSN codes, shipping fee rules). |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Cashback Mechanism | Whether cashback is instant discount, post-delivery wallet credit, or Razorpay-level cashback. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Guest Cart Support | Whether unauthenticated guest carts exist and merge upon login. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Currency Scope | Single currency (`INR`) vs. multi-currency support. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Bundling | Pricing (#7) and Cart/Checkout (#8) bundled in M05 with separate tables and atomic `coupon_redemptions`. |
