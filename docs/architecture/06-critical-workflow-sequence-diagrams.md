# 06 - Critical Workflow Sequence Diagrams

**Document Status (verified against repository 2026-12-15):** Current diagrams describe the `IMPLEMENTED` source baseline (uncommitted working tree) and explicitly separate **PLANNED** / **OPEN BUSINESS DECISION** items and historical prior-audit runtime evidence.

**Execution status:** Static source verification only. No tests, builds, Testcontainers, or services were run for this pass; **`NOT VERIFIED`** at runtime. Statements about failures/defects observed in the earlier audit are labeled **historical prior-audit evidence**.

**Legend / reading rules:**
- Solid arrows are implemented synchronous calls in current source.
- `Note over` blocks mark conflicts, gaps, or historical evidence.
- Dashed/PLANNED subsections describe approved target behavior that **does not exist in current code** (for example no online offer, private S3 product-photo uploads, email/SMS delivery, Kafka domain events). Payment Razorpay/COD/refund/webhook/idempotency flows are implemented in source and shown in §2; production Razorpay credentials/policy remain open (OD-07).
- All internal REST calls use `X-Internal-Token` (`revocart.internal.token` default `revocart-local-internal-token`) and no configured timeouts/retries/circuit breakers. Gateway routes strip client-supplied identity headers and validate JWTs via identity JWKS (see `02`).
- Master decision IDs D-01..D-08 / OD-01..OD-13 are defined in `01-architecture-overview-and-service-reconciliation.md` §6–§7.

---

## 1. Authentication, OTP, Login, Refresh/Logout and JWT Validation

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant GW as revocart-gateway :8080
    participant ID as M01 Identity :8081
    participant DB as revocart_identity
    participant Redis as Redis :6379

    Note over Client,ID: IMPLEMENTED flow (profile default local; no external email/SMS delivery)

    Client->>GW: POST /api/v1/auth/register
    GW->>ID: route /api/v1/auth/** (public)
    ID->>DB: insert user_accounts (PENDING_VERIFICATION) + user_roles BUYER
    ID->>DB: audit REGISTERED
    ID-->>Client: user summary

    Client->>GW: POST /api/v1/auth/otp/request
    GW->>ID: route
    ID->>Redis: AuthRateLimiter fixed window (local fallback if Redis down)
    ID->>DB: insert otp_challenges (BCrypt hash, TTL default 10m, attempts 0, purpose)
    Note over ID: PLANNED: actual EMAIL/SMS delivery adapter + templates.<br/>Local profile exposes devCode when expose-code=true (default in application-local.yml)
    ID-->>Client: OtpRequestResponse (devCode only when exposed)

    Client->>GW: POST /api/v1/auth/otp/verify
    GW->>ID: route
    ID->>DB: verify hash/expiry/attempts, activate user ACTIVE, mark verified
    ID->>DB: insert refresh_sessions (hashed token, family_id)
    ID-->>Client: RS256 access JWT (15m) + opaque refresh token (7d)

    Client->>GW: POST /api/v1/auth/login
    GW->>ID: route
    ID->>Redis: rate-limit check (Redis or local fallback)
    ID->>DB: lookup user, BCrypt password compare, require ACTIVE
    ID->>DB: insert refresh_sessions + audit LOGIN_SUCCESS/LOGIN_FAILED
    ID-->>Client: access JWT + refresh token

    Client->>GW: POST /api/v1/auth/token/refresh
    GW->>ID: route
    ID->>DB: lookup token_hash
    alt valid active session
        ID->>DB: revoke old session row, insert rotated session in same family
        ID-->>Client: new access JWT + new refresh token
    else reuse of revoked session
        ID->>DB: revoke entire family_id
        ID->>DB: audit REFRESH_TOKEN_REUSE_DETECTED
        ID-->>Client: 401 UNAUTHORIZED
    end

    Client->>GW: POST /api/v1/auth/logout (Bearer access token)
    GW->>GW: authenticate JWT via JWKS
    GW->>ID: route authenticated
    ID->>DB: revoke presented refresh token and/or all refresh sessions
    Note over GW,ID: Access token remains cryptographically valid until expiry.<br/>Identity service AccountStateTokenValidator checks account ACTIVE + tokenVersion on identity-validated requests;<br/>gateway and other services only validate JWT signature/issuer/JWKS (gap SEC-04)
    ID-->>Client: logout response

    Client->>GW: GET /api/v1/auth/.well-known/jwks.json
    GW->>ID: public route
    ID-->>Client: RSA JWK set

    rect rgb(245, 245, 255)
    Client->>GW: Any protected API request with Bearer JWT
    GW->>GW: GatewaySecurityConfig matcher + JwtAuthenticationConverter
    GW->>GW: IdentityContextGlobalFilter strips spoofed X-User-*, X-Staff-Id, X-Internal-Token
    GW->>GW: resolve/inject X-Correlation-Id; inject verified X-User-Id/Roles/Permissions (+ X-Staff-Id only if JWT claim exists)
    GW->>ID: downstream lb:// route (or target service validates JWT directly via JWKS)
    Note over ID: JwtTokenProvider claims: iss, sub, roles, permissions, isInternalStaff, tokenVersion.<br/>No staffId claim is issued; no Super Admin flag, lockout, or permission-group claims exist; MFA/TOTP was removed.<br/>Expanded IAM features are PLANNED / OPEN BUSINESS DECISION OD-04, OD-05, OD-06
    end

    Note over ID: IMPLEMENTED identity-only outbox/Kafka consumer for StaffOffboarded (section 7).<br/>Password reset endpoint absent despite PASSWORD_RESET purpose enum.<br/>Prior audit (historical, NOT VERIFIED now): identity /internal/v1/identity/stats returned 500 on bad token.
```

**Post-conditions / evidence notes:**
- BCrypt password hashing; password length `@Size(min=8,max=128)` only — complexity/breach/history checks are `PLANNED` (OD-06).
- Only `ADMIN` and `BUYER` roles (V8); legacy `PARTNER` role seed migrated/removed.
- Admin bootstrap is CLI `--bootstrap-admin` with env credentials; no seeded admin/public endpoint.
- Identity permissions (`IDENTITY_*` authority codes) are enforced only on identity admin endpoints. Permission groups + Redis permission cache and cross-service permission enforcement are `PLANNED`/`OPEN BUSINESS DECISION` OD-05.
- `AuthRateLimiter` uses Redis `m01:ratelimit:*` with local fallback; gateway also has Redis fixed-window rate limiting (default 120/min; login 10/min; OTP 5/min; checkout 20/min; payments 20/min).

---

## 2. Buying: Cart, Checkout, Order, Payment and Fulfillment

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant GW as Gateway :8080
    participant M05 as M05 Pricing/Checkout :8085
    participant M03 as M03 Catalog :8083
    participant M04 as M04 Inventory :8084
    participant M06 as M06 Orders :8086
    participant M07 as M07 Payments :8087
    participant M09 as M09 Notifications :8089
    participant DB as Service DBs

    Note over Buyer,DB: Implemented baseline (BUYER role required on buyer controllers)

    Buyer->>GW: POST /api/v1/carts/items {productId, quantity}
    GW->>M05: route /api/v1/carts/**
    M05->>M03: GET /internal/v1/catalog/products/{id} + X-Internal-Token
    M03-->>M05: product (status, price; no stock field)
    M05->>M04: GET /internal/v1/inventory/availability/{id}
    M04-->>M05: availableUnits (serialized + quantity)
    M05->>M05: validate ACTIVE, quantity 1..20, cumulative qty <= available
    M05->>DB: insert/update carts + cart_items (price/name snapshot)
    M05-->>Buyer: cart response

    Buyer->>GW: GET /api/v1/checkout/preview
    GW->>M05: route
    M05->>DB: read cart items; shipping = config revocart.pricing.shipping-fee (default 0)
    M05-->>Buyer: preview (subtotal, shipping, total, currency)

    Buyer->>GW: POST /api/v1/checkout/orders {shippingAddress}
    GW->>M05: route (checkout rate limit 20/min)
    M05->>DB: read cart + items (empty => 400 CART_EMPTY)
    loop each cart item
        M05->>M03: GET /internal/v1/catalog/products/{id}
        M03-->>M05: product status/price
        M05->>M05: verify ACTIVE
    end
    M05->>M05: compute subtotal, shipping, total; reference CHK-yyyyMMdd-...
    M05->>M04: POST /internal/v1/inventory/reservations {reference, CHECKOUT, items[]}
    M04->>DB: lock rows/units; insert reservation ACTIVE + reserve stock/units + movements
    alt insufficient or concurrent conflict
        M04-->>M05: 409 INSUFFICIENT_STOCK / RESERVATION_CONFLICT
        M05-->>Buyer: error; transaction rolls back
    end
    M04-->>M05: reservation ACTIVE (expires from configurable TTL)
    M05->>M06: POST /internal/v1/orders {userId, items, totals, shippingAddress, reservationReference}
    M06->>DB: insert orders (PENDING_PAYMENT, reservation_reference) + order_items snapshot + history
    M06-->>M05: order
    alt order creation fails
        M05->>M04: POST /internal/v1/inventory/reservations/{ref}/release (best effort)
        M05-->>Buyer: error returned
    end
    M05->>DB: delete cart_items, touch cart
    M05-->>Buyer: order response
    Note over M05,M04: Reservation/TTL is implemented at source level; exact business TTL and payment-failure policy are pending (OD-08 pending details).<br/>M05 schema still has only carts/cart_items; reservations live in M04.

    Buyer->>GW: POST /api/v1/payments {orderId, method} + Idempotency-Key
    GW->>M07: route (payments rate limit 20/min)
    M07->>M07: idempotency check (same user+key: non-FAILED replays; FAILED allows new row V4; other order => 409)
    M07->>M06: GET /internal/v1/orders/{id}
    M06-->>M07: order (userId, status, total, currency, orderNumber)
    M07->>M07: check owner match (404 otherwise), status PENDING_PAYMENT, no active payment (SUCCESS/PROCESSING/PAID_PENDING_CONFIRMATION/PENDING_COD)
    alt method COD
        M07->>DB: insert purchase_payments PENDING_COD (key stored), audit PAYMENT_INITIATED
        M07->>M06: POST /internal/v1/orders/{id}/payment-confirmed
        M06->>M06: if already CONFIRMED/PACKED/SHIPPED/DELIVERED return idempotently
        M06->>M04: POST /internal/v1/inventory/reservations/{ref}/commit
        M04->>M04: reduce on-hand/reserved (quantity) or mark device SOLD; write SALE movements
        alt reservation already expired/released
            M04-->>M06: 409 RESERVATION_NOT_ACTIVE
            M06-->>M07: error; order transaction rolls back (stays PENDING_PAYMENT)
        end
        M06->>DB: UPDATE orders status CONFIRMED + history (actor SYSTEM, paymentRef)
        M06->>M09: POST /internal/v1/notifications {ORDER_CONFIRMED}
        M09->>DB: insert notifications row (in-app)
        M06-->>M07: order
        alt confirmation succeeds
            M07->>DB: audit COD_PAYMENT_CONFIRMED
            M07-->>Buyer: 201 PENDING_COD
        else confirmation fails
            M07->>DB: UPDATE purchase_payments FAILED + failure_reason; audit PAYMENT_FAILED
            M07-->>Buyer: error propagated
        end
    else online method (UPI/CARD/NETBANKING/WALLET)
        M07->>DB: insert purchase_payments PROCESSING (key stored), audit PAYMENT_INITIATED
        M07->>Razorpay: create order (requires RAZORPAY_KEY_ID/KEY_SECRET)
        alt gateway order creation fails
            M07->>DB: UPDATE purchase_payments FAILED + failure_reason; audit PAYMENT_FAILED
            M07-->>Buyer: error propagated
        else gateway order created
            M07->>DB: store gateway_order_id + gateway_reference; audit GATEWAY_ORDER_CREATED
            M07-->>Buyer: 201 PROCESSING with gateway order
            Buyer->>GW: POST /api/v1/payments/{id}/verify {razorpayOrderId, razorpayPaymentId, razorpaySignature}
            GW->>M07: route
            M07->>M07: verify checkout HMAC signature (RAZORPAY_KEY_SECRET)
            M07->>DB: UPDATE purchase_payments PAID_PENDING_CONFIRMATION + gateway_payment_id/signature/paid_at; audit PAYMENT_SIGNATURE_VERIFIED
            M07->>M06: POST /internal/v1/orders/{id}/payment-confirmed
            M06->>M04: commit reservation; M06 confirms order and notifies ORDER_CONFIRMED
            alt confirmation succeeds
                M07->>DB: UPDATE purchase_payments SUCCESS + completed_at; audit PAYMENT_SUCCESS
                M07-->>Buyer: 200 SUCCESS
            else confirmation fails
                M07->>DB: audit ORDER_CONFIRMATION_PENDING; payment stays PAID_PENDING_CONFIRMATION
                M07-->>Buyer: error propagated (verify can be retried)
            end
        end
    end
    Note over Buyer,M07: Webhook POST /api/v1/webhooks/payments/razorpay verifies X-Razorpay-Signature, stores unique provider+event_id in payment_webhook_events, handles payment/refund events (duplicates return DUPLICATE).<br/>Missing gateway/webhook secrets return 503 PAYMENT_*_NOT_CONFIGURED.

    Buyer->>GW: POST /api/v1/orders/{id}/cancel
    GW->>M06: route /api/v1/orders/**
    M06->>M06: ownership check (404 on mismatch); allowed only PENDING_PAYMENT or CONFIRMED
    M06->>M04: POST /internal/v1/inventory/reservations/{ref}/release
    M04->>M04: ACTIVE hold returned (RESERVATION_RELEASED) or committed sale reversed (RETURNED/device AVAILABLE)
    M06->>DB: status CANCELLED + history (actor BUYER)
    M06-->>Buyer: order
    Note over M06,M07: Paid-order cancellation does NOT call payment service/refund automatically;<br/>payment remains SUCCESS unless an admin/internal refund is recorded (OD-07)

    Note over Buyer,M06: Admin fulfillment via POST /api/v1/admin/orders/{id}/status (ROLE_ADMIN):
```

**Admin fulfillment transitions (implemented source, `OrderService`):**
- Allowed target set `{CONFIRMED, PACKED, SHIPPED, DELIVERED, CANCELLED}`.
- Transition checks: `PENDING_PAYMENT -> CANCELLED`; `CONFIRMED -> PACKED | CANCELLED`; `PACKED -> SHIPPED`; `SHIPPED -> DELIVERED`; same-status is a no-op returning current order.
- Cancellation releases the linked M04 reservation (active hold or committed sale); every non-noop status change writes `order_status_history` and calls `POST /internal/v1/notifications` (`ORDER_<target>`).
- No courier/tracking, pickup vs delivery, returns/exchange/warranty, GST invoice, or review workflow exists (`PLANNED`, OD-10).

---

## 3. Supplier Stock Intake, Inspection, Quality Approval and Inventory Availability

```mermaid
sequenceDiagram
    autonumber
    actor Admin
    participant GW as Gateway :8080
    participant M04 as M04 Inventory :8084
    participant M03 as M03 Catalog :8083
    participant DB as revocart_inventory_refurb

    Note over Admin,DB: Implemented baseline — external supplier is offline; no supplier portal/account/PO system

    Admin->>GW: POST /api/v1/admin/inventory/supplier-stock {receipt, units[]}
    GW->>M04: route (ROLE_ADMIN)
    M04->>DB: insert supplier_stock_receipts (supplier_name, optional invoice ref, warehouse FK, total_units)
    M04->>DB: insert inventory_devices per unit (SUPPLIER_STOCK, INTAKE_PENDING, supplier_receipt_id, condition checklist, acquisition cost)
    M04->>DB: insert inventory_movements + actor audit
    M04-->>Admin: receipt + devices

    Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/inspection
    GW->>M04: route
    M04->>DB: update inspection fields; transitions device into workflow (INTAKE_PENDING -> REFURBISHMENT_REQUIRED or QUALITY_APPROVAL etc.)
    M04->>DB: append inventory_movements
    M04-->>Admin: device detail

    opt Refurbishment required
        Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/refurbishment/start
        GW->>M04: route
        M04->>DB: update refurbishment_status IN_PROGRESS, status REFURB_IN_PROGRESS + refurb task
        Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/refurbishment/complete
        GW->>M04: route
        M04->>DB: update refurbishment_status COMPLETED + tasks
    end

    Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/quality-checks {result}
    GW->>M04: route
    M04->>DB: insert inventory_quality_checks; recompute quality_status (any FAIL => FAILED else PASSED)
    M04-->>Admin: device detail

    Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/approve
    GW->>M04: route
    M04->>M04: check quality_status PASSED, refurbishment COMPLETED/NOT_REQUIRED, not SCRAP/scrapped
    opt catalog link resolved by catalogProductId or sku
        M04->>M03: GET /internal/v1/catalog/products/{id}
        M03-->>M04: product (must exist/active, type NEW/REFURBISHED)
    end
    M04->>DB: status AVAILABLE, quality/refurb checks persisted, movement history
    Note over M04: No catalog stock call; availability is derived inside M04.
    M04-->>Admin: device AVAILABLE

    opt Aggregate quantity stock (not serialized)
        Admin->>GW: POST /api/v1/admin/inventory/stock/receipts {supplier, product/variant, qty, cost, location}
        GW->>M04: route
        M04->>DB: upsert inventory_stock_items; insert supplier_stock_receipts + RECEIVED movement
        M04-->>Admin: stock receipt
    end

    Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/move {toWarehouseId}
    GW->>M04: route
    M04->>DB: update warehouse_id + inventory_movements (from/to warehouse); RESERVED/SOLD rejected

    Admin->>GW: POST /api/v1/admin/inventory/devices/{id}/scrap
    GW->>M04: route
    Note over M04: No catalog stock adjustment; RESERVED/SOLD units cannot be scrapped.
    M04->>DB: status SCRAPPED + movement history

    Admin->>GW: POST /api/v1/admin/inventory/stock/transfers {product, from, to, qty}
    GW->>M04: route
    M04->>DB: inventory_stock_transfers + TRANSFER_OUT/TRANSFER_IN movements

    Note over Admin,M04: Implemented (source, runtime NOT VERIFIED): authoritative quantity/device stock, store-to-location mapping,<br/>reservations/expiry, quantity transfers, low-stock query/audit.<br/>PLANNED: supplier master, POs, supplier payments/reconciliation (OD-09), transfer approvals,<br/>low-stock notification channels (OD-03), exact TTL/payment-failure policy (OD-08 pending details).
```

**Public availability (`GET /api/v1/inventory/availability/{catalogProductId}`):** anonymous GET permitted at gateway/security; service combines `AVAILABLE` serialized devices with quantity `on_hand - reserved`, optionally filtered by `storeId` via the M04 store mapping. The batch form requires `productIds`; Spring returns 400 when it is missing (prior 500 is historical). Fine-grained legacy inventory permission codes exist only as identity seed rows and are not enforced (OD-05).

---

## 4. Used-Mobile Acquisition: Submission, Inspection, Offer Conflict, Payment and Inventory Intake

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    actor Admin
    participant GW as Gateway :8080
    participant M08 as M08 Operations :8088
    participant M07 as M07 Payments :8087
    participant M04 as M04 Inventory :8084
    participant M09 as M09 Notifications :8089
    participant FS as Local FS REVOCART_UPLOAD_DIR
    participant DB as revocart_operations

    Note over Buyer,DB: Implemented baseline. Offer endpoints/states conflict with approved face-to-face pricing (OPEN BUSINESS DECISION D-02/OD-01).<br/>Uploads conflict with approved product-photos-only + private S3 (D-01/OD-02).

    Buyer->>GW: POST /api/v1/selling-requests {device details, visitType, preferred slot, contact/address}
    GW->>M08: route (ROLE_BUYER, buyer group)
    M08->>DB: insert selling_requests status SUBMITTED (RC-SELL...) + status_history + audit
    M08->>DB: upsert appointments (SCHEDULED) + appointment_history
    M08->>M09: POST /internal/v1/notifications {SELLING_REQUEST_SUBMITTED}
    M09->>DB: insert notifications row
    M08-->>Buyer: customer detail

    Buyer->>GW: POST /api/v1/selling-requests/{id}/attachments (multipart file, type)
    GW->>M08: route
    M08->>M08: AcquisitionUploadService validates size <=10MB, content type JPEG/PNG/WebP/PDF
    M08->>FS: write random storage filename
    M08->>DB: insert selling_request_attachments (type IMAGE or DOCUMENT, metadata)
    Note over M08,FS: APPROVED REQUIREMENT: product photos only + private S3.<br/>Current code accepts DOCUMENT/PDF and local filesystem; no MinIO SDK declared (OD-02).<br/>Do not treat documents/invoices/identity documents as required buyer uploads.
    M08-->>Buyer: attachment metadata

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/status (e.g. UNDER_REVIEW, CONTACTED)
    GW->>M08: route (ROLE_ADMIN)
    M08->>DB: transition check per AcquisitionStatus map + update status/visible msg + history + audit
    M08->>M09: internal notification SELLING_<STATUS>
    M08-->>Admin: admin detail

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/schedule (or PATCH /api/v1/admin/appointments/{id}/reschedule)
    GW->>M08: route
    M08->>DB: upsert appointment + history; status CONTACTED -> VISIT_SCHEDULED or keep VISIT_SCHEDULED
    M08->>M09: notification SELLING_VISIT_SCHEDULED / SELLING_VISIT_RESCHEDULED

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/inspection/start
    GW->>M08: route
    M08->>DB: status INSPECTION_IN_PROGRESS + timestamps/history/audit + notification

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/inspection/complete {result PASSED|FAILED, findings, tests, photos}
    GW->>M08: route
    M08->>DB: status INSPECTION_COMPLETED or INSPECTION_FAILED; inspection fields/history/audit
    M08->>M09: notification SELLING_INSPECTION_COMPLETED / FAILED (FAILED is terminal)

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/offer {amount, notes}
    GW->>M08: route
    M08->>DB: require INSPECTION_COMPLETED (or revise while OFFER_MADE, no prior decision);<br/>store offer_amount/notes/version; status OFFER_MADE; history/audit
    M08->>M09: notification SELLING_OFFER_MADE
    Note over Admin,M08: OPEN BUSINESS DECISION OD-01 — approved model requires face-to-face pricing with NO online offer workflow.<br/>Current code still exposes this endpoint and offer columns/states.

    Buyer->>GW: POST /api/v1/selling-requests/{id}/offer/accept or /offer/decline
    GW->>M08: route (ROLE_BUYER, own request)
    M08->>DB: require OFFER_MADE and customer_decision IS NULL; set CUSTOMER_ACCEPTED or OFFER_DECLINED;<br/>customer_decision ACCEPTED/DECLINED; history/audit
    M08->>M09: notification SELLING_OFFER_ACCEPTED / DECLINED
    M08-->>Buyer: customer detail
    Note over Buyer,M08: OFFER_DECLINED terminal. Conflict with approved scope (OD-01).

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/collect {receiptReference, notes}
    GW->>M08: route
    M08->>M08: require CUSTOMER_ACCEPTED
    M08->>DB: status DEVICE_COLLECTED, collected_by/at, collection_receipt; history/audit
    M08->>M09: notification SELLING_DEVICE_COLLECTED

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/payment/initiate
    GW->>M08: route
    M08->>M08: require DEVICE_COLLECTED or PAYMENT_FAILED
    M08->>DB: status PAYMENT_PENDING; history/audit + notification SELLING_PAYMENT_PENDING

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/payment/record {outcome COMPLETED|FAILED, method, reference}
    GW->>M08: route
    M08->>M08: require PAYMENT_PENDING and offer_amount > 0
    M08->>M07: POST /internal/v1/selling-payments {sellingRequestId, customerId, amount, method BANK_TRANSFER|UPI|CASH|CHEQUE, outcome, reference, recordedBy}
    M07->>DB: insert selling_payments (RC-SPAY..., provider ref or SIM-..., status COMPLETED|FAILED, recorded_by)
    M07-->>M08: selling payment record
    Note over M07,M08: Direct payment RECORDING, not real bank/UPI payout transfer (OD-07).<br/>Razorpay purchase flow is implemented in source; payout provider integration/KYC/tax PLANNED.
    M08->>DB: status PAYMENT_COMPLETED or PAYMENT_FAILED; history/audit + notification SELLING_PAYMENT_<outcome>

    Admin->>GW: POST /api/v1/admin/selling-requests/{id}/status {"status":"COMPLETED"}
    GW->>M08: route
    M08->>M08: generic target allowed only from PAYMENT_COMPLETED via transition map
    M08->>DB: update selling_requests status COMPLETED + history + audit
    M08->>M09: notification SELLING_COMPLETED
    M08->>M04: POST /internal/v1/inventory/acquired-devices (inside @Transactional)
    M04->>M04: idempotent insert by unique selling_request_id; create device source CUSTOMER_ACQUISITION, status INTAKE_PENDING, warehouse MAIN-WH
    alt inventory intake succeeds
        M04-->>M08: device
        M08->>DB: audit INVENTORY_INTAKE_CREATED
        M08-->>Admin: admin detail COMPLETED
    else inventory intake fails (service down/token/duplicate mismatch)
        M08-->>Admin: error returned; local selling-request completion transaction rolls back
        Note over M08,M04: No compensation/outbox; retry relies on inventory idempotency (D-06)
    end
    Note over M08,DB: No DB trigger enforces immutability of completed selling requests or their history/messages/attachments/audit rows (OD-13).<br/>Earlier customer-cancel: POST /api/v1/selling-requests/{id}/cancel allowed pre-collection states only.
```

### 4.1 Approved Target Acquisition Flow (`PLANNED` — Not Implemented)

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    actor Ops as RevoCart Team ADMIN
    participant M08 as M08 Operations
    participant M04 as M04 Inventory
    participant S3 as Private S3 (PLANNED)
    participant Notify as Email/SMS/In-App Delivery (PLANNED)

    Note over Buyer,S3: TARGET SCOPE — marked PLANNED / OPEN BUSINESS DECISION (OD-01, OD-02, OD-03, OD-07, OD-13)

    Buyer->>M08: Submit selling request (device details + product photos ONLY + home or store visit)
    M08->>S3: Store product photos privately (+ metadata row)
    M08-->>Buyer: Submission acknowledgement via approved notification channels
    Ops->>M08: Review/contact; schedule home or store appointment
    Ops->>M08: Mandatory physical inspection at visit/store
    Note over Ops, M08: Face-to-face price discussion — NO online offer/counter-offer endpoint or customer accept/decline state
    Ops->>M08: Record in-person payment (recording semantics; provider/refund/tax/KYC decision pending)
    Ops->>M08: Device collected + acquisition marked COMPLETED
    M08->>M08: Enforce immutable completed record (DB-enforced / application-enforced — TBD)
    M08->>M04: Intake acquired device (idempotent / outbox or retry policy decided)
    M04-->>M08: Device INTAKE_PENDING (then inspection/quality/refurb/approval)
    M08->>Notify: Notify customer at approved lifecycle milestones (templates/logs/retries/escalation — PLANNED)
    Note over Buyer,Notify: Current code differs: online offer endpoints exist, `DOCUMENT`/PDF + local FS uploads,<br/>buyer notification inbox/read-unread exists though approved exclusion says no inbox,<br/>in-app notifications only, no immutability trigger.
```

---

## 5. In-App Notification Generation and Planned Email/SMS Delivery

```mermaid
sequenceDiagram
    autonumber
    participant Producer as M06 Orders / M08 Operations
    participant M09 as M09 Support/Notifications :8089
    participant DB as revocart_support_notification
    actor User

    Note over Producer,M09: IMPLEMENTED baseline — in-app persistence only

    Producer->>M09: POST /internal/v1/notifications (X-Internal-Token) {userId, type, title, message, relatedEntityType, relatedEntityId}
    M09->>M09: validate required user/type/title/message
    M09->>DB: INSERT notifications (is_read=false, created_at)
    M09-->>Producer: notification row

    opt Current buyer inbox API (conflicts with approved exclusion D-03/OD-03)
        User->>M09: GET /api/v1/notifications
        M09->>DB: list own notifications by user_id
        User->>M09: GET /api/v1/notifications/unread-count
        User->>M09: PATCH /api/v1/notifications/{id}/read
        M09->>DB: UPDATE notifications SET is_read=true, read_at=NOW() WHERE id=? AND user_id=?
        Note over M09: Cross-user read returns 404.<br/>Approved exclusions state NO buyer notification inbox/read-unread; removal/exception is OPEN BUSINESS DECISION OD-03.
        User->>M09: POST /api/v1/notifications/read-all
    end

    Note over User,DB: Email/SMS provider integration, templates, delivery logs, retries/DLT, escalation rules,<br/>admin alerts are PLANNED (OD-03/OD-12). No webhook handler for /api/v1/webhooks/notifications/**<br/>(gateway route exists, no controller; prior audit returned 500, historical).
```

### 5.1 Planned Delivery Pipeline (`PLANNED`)

```mermaid
sequenceDiagram
    autonumber
    participant Producer as Domain Services
    participant M09 as M09 Notification Orchestrator (target)
    participant Tpl as Template/Preference Store
    participant Kafka as Kafka Event/Outbox/DLT
    participant Email as Email Provider (PLANNED)
    participant SMS as SMS Provider (PLANNED)

    Note over Producer,SMS: PLANNED — does not exist in current code (OD-03, OD-12, OD-13)

    Producer->>M09: Notification request / domain event
    M09->>Tpl: Resolve approved template + channel preferences
    M09->>Kafka: Persist outbox/delivery job (transactional)
    Kafka->>M09: Relay/dispatch with retries + backoff
    M09->>Email: Send templated email (logs) — or
    M09->>SMS: Send SMS/OTP (logs)
    alt delivery fails permanently
        M09->>Kafka: Publish to DLT / dead-letter store
        M09->>M09: Escalate/admin alert per approved policy
    end
    Note over M09: Logs, retry policy, escalation contacts/escalation rules,<br/>provider selection/config are OPEN BUSINESS DECISION.
```

---

## 6. Reporting Aggregation and Section Degradation

```mermaid
sequenceDiagram
    autonumber
    actor Admin
    participant GW as Gateway :8080
    participant M10 as M10 Reporting :8090
    participant M01 as M01 Identity :8081
    participant M03 as M03 Catalog :8083
    participant M04 as M04 Inventory :8084
    participant M06 as M06 Orders :8086
    participant M07 as M07 Payments :8087
    participant M08 as M08 Operations :8088
    participant M09 as M09 Support/Notifications :8089

    Note over GW,M09: Source design: ROLE_ADMIN only, stateless aggregation over internal stats endpoints.<br/>Historical prior audit: M10 failed startup (missing RestClient.Builder bean) => gateway 503.<br/>Phase C added an explicit builder bean; runtime remains NOT VERIFIED (D-04).

    Admin->>GW: GET /api/v1/admin/analytics/overview (or /reports/overview)
    GW->>GW: JWT validation + role ADMIN matcher
    GW->>M10: route /api/v1/admin/analytics/** (lb://)
    M10->>M01: GET /internal/v1/identity/stats [X-Internal-Token]
    M10->>M03: GET /internal/v1/catalog/stats
    M10->>M04: GET /internal/v1/inventory/stats
    M10->>M06: GET /internal/v1/orders/stats
    M10->>M07: GET /internal/v1/payments/stats
    M10->>M08: GET /internal/v1/selling-requests/stats
    M10->>M09: GET /internal/v1/support/stats
    M10->>M09: GET /internal/v1/notifications/stats
    Note over M10,M09: Seven RestClient instances built in constructor (identity, catalog, inventory, order, payment, operations, support).<br/>No timeouts/retries/circuit breakers configured; reporting persists `report_snapshots` (M10 V2) and aggregates live stats endpoints.
    alt each section fetch succeeds
        Service-->>M10: stats map
        M10->>M10: Section(available=true, data=map)
    else RestClientResponseException (4xx/5xx) or ResourceAccessException/RestClientException
        M10->>M10: Section(available=false, httpStatus or null, error message)
    end
    M10-->>Admin: Overview {generatedAt, degraded=any unavailable, sections:{customers,catalog,inventory,orders,payments,acquisitions,support,notifications}}
    Note over M10: Section endpoints also exposed individually under /api/v1/admin/analytics/{customers,catalog,...}.<br/>Prior audit (historical): /internal/v1/identity/stats returned 500 on missing/wrong token (relevant to identity section).<br/>Expanded reporting (historical trends, exports, date filters, GST/finance, notifications email/SMS metrics) PLANNED.
```

**Planned reporting evolution (`PLANNED`, OD-12/OD-13):** Kafka/event-driven read models or scheduled snapshots, export generation/download, configurable date ranges, audit of report access, and finance/GST reconciliation are not implemented; current reporting is live aggregation from owning-service stats endpoints once startup wiring is fixed.

---

## 7. Identity Outbox Relay, Retry/Replay and Kafka Consumer Reliability (`IMPLEMENTED` — Identity Only)

```mermaid
sequenceDiagram
    autonumber
    actor Admin
    participant Domain as Identity Domain Service
    participant DB as revocart_identity
    participant Relay as OutboxRelayScheduler
    participant Kafka as Kafka :9092
    participant Consumer as StaffOffboardedConsumer
    participant DLT as DLT Topic

    Domain->>DB: @Transactional business change + OutboxService.enqueue (outbox_events PENDING, EventEnvelope payload)
    Note over DB: Tables: outbox_events (V6 retry cols), processed_events, outbox_replay_audit (V7).<br/>Topic constants: revocart.identity.account-status.v1 (producer); consumer topic revocart.workforce.staff.v1 (default).

    loop @Scheduled fixedDelay (default 5000ms, outbox.relay-enabled default true)
        Relay->>DB: claim due PENDING rows in transaction (SELECT ... FOR UPDATE, batch, set next_retry_at=now+claimTimeout)
        Relay->>Kafka: kafkaTemplate.send(topic, aggregateId, payload).get(3s)
        alt publish succeeds
            Relay->>DB: UPDATE outbox_events PUBLISHED, published_at=now, clear next_retry_at/last_error
        else publish fails
            Relay->>DB: retry_count++; last_error; if attempts >= maxAttempts(5) => FAILED + failed_at;<br/>else PENDING with exponential backoff + jitter next_retry_at
        end
    end

    opt Admin outbox administration (ADMIN + IDENTITY_OUTBOX_READ / IDENTITY_OUTBOX_REPLAY)
        Admin->>DB: GET /api/v1/admin/outbox-events/failed, GET /{eventId}
        Admin->>DB: POST /{eventId}/replay (only FAILED): status -> PENDING, retry_count=0, clear errors/publishedAt;<br/>insert outbox_replay_audit (SUCCESS, actor, reason, correlationId)
    end

    Kafka->>Consumer: deliver revocart.workforce.staff.v1 message (group revocart-identity-service)
    Consumer->>Consumer: parse EventEnvelope; require eventType=StaffOffboarded + userId UUID
    Consumer->>DB: check processed_events PK(event_id, 'revocart-identity-service'); duplicate => skip
    Consumer->>DB: deactivate user, delete user_permissions, increment token_version, revoke refresh sessions,<br/>insert identity audit STAFF_OFFBOARDED_REVOKED, enqueue UserAccountStatusChanged to account-status topic,<br/>insert processed_events (idempotent @Transactional)
    alt transient/processing failure
        Consumer->>Consumer: DefaultErrorHandler exponential backoff retries (retryMaxAttempts default 3)
        Consumer->>DLT: publish failed record to revocart.identity.staff-offboarded.DLT (timeout 5000ms)
        Note over Consumer,DLT: If DLT publish fails, retry state retained to avoid infinite fresh retry loops.<br/>See protected docs/development/KAFKA-*-*.md (unchanged).
    end

    Note over Domain,DLT: Only M01 has implemented business outbox/relay/consumer/DLT.<br/>Other 8 services include Kafka starter/YAML config only (CONFIGURED ONLY).<br/>No producer for StaffOffboarded exists in repo (workforce module not implemented).<br/>Broad domain event choreography is PLANNED / OPEN BUSINESS DECISION OD-12.
```

**Sources of truth for reliability mechanics:** protected `docs/development/KAFKA-OUTBOX-RETRY.md`, `KAFKA-OUTBOX-RECOVERY.md`, `KAFKA-CONSUMER-RELIABILITY.md` (preserved unchanged in this documentation pass). Historical identity Failsafe integration tests cover outbox claiming/replay/consumer reliability (41 IT tests in 9 suites historically passed); fresh execution is **`NOT VERIFIED`**.
