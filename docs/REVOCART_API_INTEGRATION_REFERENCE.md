# RevoCart Backend — API Integration Reference

Version: 1.0 (2026-12-30)
Scope: all frontend-facing endpoints under `/api/v1`, derived from controllers and DTOs in source.
Related: module details in `docs/REVOCART_MODULE_FEATURE_DOCUMENTATION.md`; screens in `docs/REVOCART_FRONTEND_DEVELOPMENT_GUIDE.md`; gaps in `docs/REVOCART_BACKEND_FEATURE_GAP_ANALYSIS.md`.

## 0. Global rules

| Item | Value |
| --- | --- |
| Base URL (local) | `http://localhost:8080/api/v1` |
| Transport | HTTPS in deployed environments; JSON unless noted |
| Auth header | `Authorization: Bearer <accessToken>` |
| Content type | `application/json`; multipart for media/attachment upload |
| Public roles | `BUYER`, `ADMIN` |
| Gateway admin rule | `/api/v1/admin/**` requires `ROLE_ADMIN` |
| Gateway buyer rule | buyer flows require `ROLE_ADMIN` or `ROLE_BUYER` |
| Internal endpoints | `/internal/v1/**` and `/api/v1/internal/**` are NOT frontend APIs; gateway returns 403/denies them; services require `X-Internal-Token` |
| Webhooks | provider-only; excluded from frontend API list |

Counts in this reference: **316 frontend-facing endpoints** (public, buyer, admin) plus **42 non-frontend endpoints** (internal service APIs, provider webhooks, JWKS, gateway Swagger config). All endpoints inspected total 358.

### Error response shape

```json
{
  "timestamp": "2026-01-01T10:00:00Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Human readable message",
  "path": "/api/v1/carts/items",
  "correlationId": "abc-123",
  "fieldErrors": [{ "field": "email", "code": "NotBlank", "message": "Email is required" }]
}
```

HTTP meanings: `400` validation/business rule, `401` missing/expired token or invalid credentials, `403` wrong role/permission or suspended account, `404` not found, `409` duplicate/state conflict, `423` account locked, `429` rate limit (read `Retry-After`).

### Pagination

Most list endpoints return `{ content[], page, size, totalElements, totalPages, first, last }`. `GET /admin/outbox-events/failed` returns Spring Data `Page` (`content, pageable, totalElements, totalPages, last, size, number, sort, numberOfElements, first, empty`). Some endpoints (returns, warranty claims, media, purchase orders, invoices) return a map with `content` and paging fields.

### Rate limits (gateway)

| Policy | Limit |
| --- | --- |
| Default | 120 requests / minute |
| `POST /auth/login` | 10 / minute |
| `/auth/otp/**` | 5 / minute |
| `/checkout/**` | 20 / minute |
| `/payments/**` | 20 / minute |

### Idempotency headers/fields

`Idempotency-Key` header: `POST /checkout/orders`, `POST /payments`, `POST /admin/payments/{paymentId}/refunds`.
Body field: `ReceiveRequest.idempotencyKey` for `POST /admin/purchase-orders/{id}/receipts`; `dedupeKey` for internal notification dispatch.

### Permission short names used in tables

| Short name | Real permission codes (any one) |
| --- | --- |
| IDENTITY_ADMIN | `IDENTITY_STAFF_CREATE`, `IDENTITY_PERM_MANAGE`, `IDENTITY_USER_STATUS`, `IDENTITY_ROLE_PERM_READ`, `IDENTITY_ROLE_PERM_MANAGE`, `IDENTITY_OUTBOX_READ`, `IDENTITY_OUTBOX_REPLAY` |
| CATALOG_ADMIN | `CATALOG_WRITE`, `CATALOG_PUBLISH`, `SEARCH_ADMIN` |
| INVENTORY_ADMIN | `INVENTORY_ADJUST`, `INVENTORY_TRANSFER`, `REFURB_INTAKE`, `REFURB_TECH`, `QUALITY_APPROVE` |
| PRICING_ADMIN | `PRICING_WRITE`, `PROMO_WRITE` |
| ORDER_ADMIN | `ORDER_READ`, `ORDER_CANCEL`, `RETURN_APPROVE` |
| PAYMENT_ADMIN | `PAYMENT_READ`, `PAYMENT_REFUND`, `PAYMENT_RECONCILE`, `PAYOUT_EXECUTE` |
| STORE_OPS_ADMIN | `STORE_MANAGE`, `WORKFORCE_MANAGE`, `WORKFORCE_SCHEDULE`, `REPAIR_ASSIGN`, `REPAIR_DIAGNOSE`, `REPAIR_QC` |
| SUPPORT_ADMIN | `SUPPORT_READ`, `SUPPORT_ESCALATE`, `RETURN_APPROVE` |
| REPORTING_ADMIN | `ANALYTICS_SALES_READ`, `ANALYTICS_INVENTORY_READ`, `ANALYTICS_REPAIR_READ`, `ANALYTICS_SUPPORT_READ`, `ANALYTICS_FINANCE_READ`, `REPORT_EXPORT`, `REPORT_READ` |

Each table row lists the module permission set where the controller applies one. Actual codes are in the section header notes. Auth column: `Public`, `User` (any valid token), `Buyer` (`ROLE_BUYER`), `Buyer/User` (BUYER or ADMIN where controller allows), `Admin` (`ROLE_ADMIN` + listed permission unless "ROLE_ADMIN only").

---

## 1. Public and buyer endpoints

### 1.1 Identity and account (`revocart-identity-service`)

| Method | Path | Auth | Request | Success response | Notes / errors |
| --- | --- | --- | --- | --- | --- |
| POST | `/auth/register` | Public | `RegisterRequest { fullName, email, phone, password, requestedRole }` | 201 `RegisterResponse { userId, accountStatus, roles, message }` | fullName 2–150, E.164 phone, password DTO 8–128 + service policy 12+ upper/lower/digit/symbol, breach check; `400 VALIDATION_FAILED`, `409` duplicate |
| POST | `/auth/otp/request` | Public | `OtpRequest { target, channel EMAIL\|SMS, purpose REGISTRATION\|LOGIN\|PASSWORD_RESET }` | `OtpRequestResponse { target, expiresAt, message, devCode? }` | TTL 10 min, resend cooldown 60 s; `devCode` only when `REVOCART_OTP_EXPOSE_CODE=true`; 5 req/min |
| POST | `/auth/otp/verify` | Public | `OtpVerifyRequest { target, purpose, otpCode, deviceInfo? }` | `AuthTokenResponse { accessToken, refreshToken, tokenType, expiresInSeconds, user { userId, roles, isInternalStaff } }` | max 5 attempts; activates account |
| POST | `/auth/login` | Public | `LoginRequest { identifier, password, deviceInfo? }` | `AuthTokenResponse` | `401 AUTH_INVALID_CREDENTIALS`, `423 AUTH_ACCOUNT_LOCKED` (5 fails, 15 min), 10 req/min |
| POST | `/auth/token/refresh` | Public | `{ refreshToken }` | `AuthTokenResponse` | refresh token rotates; invalid/revoked `401` |
| POST | `/auth/logout` | User | `{ refreshToken?, revokeAllSessions? }` | 204 | requires valid access token |
| POST | `/auth/password-reset/request` | Public | `{ email }` | `OtpRequestResponse` | triggers reset OTP |
| POST | `/auth/password-reset/confirm` | Public | `{ target, otpCode, newPassword }` | 204 | newPassword 12–128 + policy; errors as OTP/policy |
| GET | `/auth/.well-known/jwks.json` | Public (non-UI) | — | JWKS | not for frontend UI |
| GET | `/users/me` | User | — | `UserProfileResponse { userId, fullName, email, phone, accountStatus, isInternalStaff, roles[], permissions[{code, locationScope}], createdAt }` | — |
| PUT | `/users/me` | User | `{ fullName, phone }` | `UserProfileResponse` | validation per DTO |

### 1.2 Catalog, search, recommendations, wishlist (`revocart-catalog-search-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/products` | Public | `query, category, brand, productType, sort=featured\|newest\|priceAsc\|priceDesc, page=0, size=12` | `PageResponse<ProductResponse>` | ACTIVE products; `ProductResponse { id, sku, name, brand, category, description, productType, price, currency, imageUrl, specs, status, featured, createdAt, updatedAt }` |
| GET | `/products/{id}` | Public | — | `ProductResponse` | non-ACTIVE/unknown `404 PRODUCT_NOT_FOUND` |
| GET | `/categories` | Public | — | `FacetResponse[] { name, productCount }` | — |
| GET | `/brands` | Public | — | `FacetResponse[]` | — |
| GET | `/search/products` | Public | `query, category, brand, model, productType, priceMin, priceMax, discountMin, discountMax, featured, variantSku, sort, page, size` | `PageResponse<SearchProductResponse>` | facets included |
| POST | `/search/products` | Public | `SearchRequest` (same fields + `attributes{key:value}`) | `PageResponse<SearchProductResponse>` | — |
| GET | `/products/{id}/variants` | Public | — | `VariantResponse[]` | — |
| GET | `/products/{id}/media` | Public | — | `ProductMediaResponse[]` | — |
| GET | `/products/{id}/attributes` | Public | — | `{ attributeName: value }` | — |
| GET | `/recommendations/homepage` | User | `limit=8` | `SearchProductResponse[]` | gateway requires token (not public) |
| GET | `/recommendations/products/{id}` | User | `limit=8` | `SearchProductResponse[]` | gateway requires token |
| GET | `/recommendations/cart` | User | `productIds` (repeat/comma), `limit=8` | `SearchProductResponse[]` | gateway requires token |
| GET | `/wishlist` | Buyer | — | `WishlistItemResponse[]` | class-level `hasRole('BUYER')` |
| POST | `/wishlist/items` | Buyer | `{ productId }` | 201 `WishlistItemResponse` | validation per DTO |
| DELETE | `/wishlist/items/{productId}` | Buyer | — | 204 | remove by product ID |

### 1.3 Inventory availability (`revocart-inventory-refurb-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/inventory/availability/{catalogProductId}` | Public | `storeId?` | `AvailabilityResponse { catalogProductId, storeId, availableUnits, reservedUnits, totalTrackedUnits, serializedAvailableUnits, serializedReservedUnits, quantityOnHandUnits, quantityReservedUnits, quantityAvailableUnits, inventoryModel, purchasable }` | — |
| GET | `/inventory/availability` | Public | `productIds` (repeat or comma), `storeId?` | `AvailabilityResponse[]` | batch stock/purchasable |

### 1.4 Cart, checkout and pricing (`revocart-pricing-checkout-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/carts` | Buyer | — | `CartResponse { cartId, items[], itemCount, subtotal, currency, updatedAt }` | item: `{ id, productId, sku, name, brand, imageUrl, productType, unitPrice, currency, quantity, lineTotal }` |
| POST | `/carts/items` | Buyer | `{ productId, quantity? }` | 201 `CartResponse` | quantity defaults 1 |
| PATCH | `/carts/items/{itemId}` | Buyer | `{ quantity }` | `CartResponse` | itemId is cart item ID |
| DELETE | `/carts/items/{itemId}` | Buyer | — | `CartResponse` | — |
| DELETE | `/carts` | Buyer | — | `CartResponse` (empty) | — |
| GET | `/checkout/preview` | Buyer | `couponCode?, fulfillmentMode=DELIVERY\|PICKUP, storeId?, state?, city?, pincode?` | `CheckoutPreviewResponse { items, itemCount, subtotal, shippingFee, total, currency, discountAmount, couponDiscountAmount, taxAmount, cgstAmount, sgstAmount, igstAmount, couponCode, fulfillmentMode, shippingZoneName, etaMinDays, etaMaxDays }` | source of truth for totals |
| POST | `/checkout/orders` | Buyer | Header `Idempotency-Key?`; `CheckoutRequest { shippingAddress{fullName,phone,line1,line2,city,state,pincode}, couponCode, fulfillmentMode DELIVERY\|PICKUP, storeId, paymentMethod UPI\|CARD\|NETBANKING\|WALLET\|COD, pickupContactName, pickupContactPhone }` | 201 order map | `409 IDEMPOTENCY_KEY_REUSED`, `409 ORDER_IN_PROGRESS`; 20 req/min |
| POST | `/pricing/shipping/quote` | Buyer/Admin | `{ pincode, city, state, subtotal }` | shipping quote map | controller `hasAnyRole('BUYER','ADMIN')` |
| GET | `/pricing/gst-configuration` | User | — | `GstRegistrationResponse` | token required at gateway (not public) |

### 1.5 Orders and fulfillment (`revocart-order-fulfillment-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/orders` | Buyer | `status?, query?, page=0, size=10` | `PageResponse<OrderSummary { id, orderNumber, userId, status, total, currency, itemCount, createdAt, updatedAt, paymentStatus, refundStatus }>` | own orders |
| GET | `/orders/{id}` | Buyer | — | `OrderResponse { id, orderNumber, userId, status, subtotal, shippingFee, total, currency, reservationReference, shippingAddress, items[], timeline[], createdAt, updatedAt, discountAmount, couponDiscountAmount, taxAmount, cgstAmount, sgstAmount, igstAmount, couponCode, fulfillmentMode, storeId, paymentStatus, refundStatus }` | `404 ORDER_NOT_FOUND` |
| POST | `/orders/{id}/cancel` | Buyer | — | `OrderResponse` | only `PENDING_PAYMENT`/`CONFIRMED`; else conflict |
| GET | `/orders/{orderId}/shipments` | Buyer | — | shipments list | own order |
| POST | `/orders/{orderId}/cancel-items` | Buyer | `CancelItemsRequest` | updated order | partial cancellation |
| GET | `/orders/{orderId}/invoice` | Buyer | — | invoice data | own order |

### 1.6 Payments (`revocart-payment-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/payments` | Buyer | `status?, page=0, size=10` | `PageResponse<PurchasePaymentResponse>` | own payments |
| GET | `/payments/{id}` | Buyer | — | `PurchasePaymentResponse` | `404 PAYMENT_NOT_FOUND` |
| POST | `/payments` | Buyer | Header `Idempotency-Key?`; `{ orderId, method UPI\|CARD\|NETBANKING\|WALLET\|COD }` | 201 `PurchasePaymentResponse { id, orderId, amount, currency, status, method, gatewayOrderId, razorpayKeyId, ... }` | `400 INVALID_PAYMENT_METHOD`, `404 ORDER_NOT_FOUND`, `409 ORDER_NOT_PAYABLE`, `409 ORDER_ALREADY_PAID`, `409 IDEMPOTENCY_KEY_REUSED` |
| POST | `/payments/{id}/verify` | Buyer | `{ razorpayOrderId, razorpayPaymentId, razorpaySignature }` | `PurchasePaymentResponse` | `400 PAYMENT_ORDER_MISMATCH`, `PAYMENT_SIGNATURE_INVALID`, `PAYMENT_GATEWAY_ORDER_MISMATCH`, `PAYMENT_AMOUNT_MISMATCH`, `PAYMENT_CURRENCY_MISMATCH`; `409 NOT_ONLINE_PAYMENT`, `PAYMENT_FAILED`, `PAYMENT_NOT_VERIFIABLE`, `PAYMENT_GATEWAY_MISMATCH`, `PAYMENT_NOT_CAPTURED`; gateway error codes `PAYMENT_GATEWAY_ERROR`, `PAYMENT_GATEWAY_UNAVAILABLE`; repeat success idempotent |
| GET | `/payments/{id}/refunds` | Buyer | — | `RefundResponse[]` | `404 PAYMENT_NOT_FOUND` |
| GET | `/selling-payments` | Buyer | `requestId?, status?, page=0, size=10` | `PageResponse<SellingPaymentResponse>` | own payouts |

### 1.7 Stores, repairs, selling requests (`revocart-operations-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/stores` | Public | `city?` | `StoreResponse[] { id, code, name, addressLine1, addressLine2, city, state, pincode, phone, email, workingDays, openTime, closeTime, slotDurationMinutes, maxBookingsPerSlot, latitude, longitude, active }` | active stores |
| GET | `/stores/{id}` | Public | — | `StoreResponse` | — |
| GET | `/stores/{id}/slots` | Public | `date=YYYY-MM-DD` | `SlotResponse[]` | date required |
| POST | `/repairs` | Buyer | `RepairBookingRequest { device, issue, storeId, date YYYY-MM-DD, slot, notes }` | 201 `RepairBookingResponse { id, device, issue, estimate, status, date, slot }` | issue options with estimates: Screen/Display 1499, Battery/Charging 899, Audio/Connectivity 599, Software/Performance 499, Other/Diagnosis 299 |
| GET | `/repairs/mine` | Buyer | — | `RepairBookingResponse[]` | own bookings |
| POST | `/repairs/{id}/estimate` | Buyer | `{ approved: true\|false }` | `RepairBookingResponse` | only in `AWAITING_CUSTOMER_APPROVAL` |
| POST | `/selling-requests` | Buyer | `CreateSellingRequest { deviceCategory, brand, model, variant, storage, purchaseYear, imeiSerial, conditionChecklist{}, accessories[], customerNotes, visitType, preferredStoreId, preferredStart, preferredEnd, addressLine1, addressLine2, city, state, pincode, customerName, customerPhone, customerEmail }` | 201 `CustomerDetail` | errors: `VALIDATION_FAILED`, `INVALID_VISIT_TYPE`, `VISIT_TIME_IN_PAST`, `INVALID_PURCHASE_YEAR`, `INVALID_EMAIL` |
| GET | `/selling-requests` | Buyer | `status?, query?, page=0, size=10` | `PageResponse<CustomerSummary>` | own requests |
| GET | `/selling-requests/{id}` | Buyer | — | `CustomerDetail` (timeline, attachments, status; offer flags present in JSON) | `404 SELLING_REQUEST_NOT_FOUND` |
| POST | `/selling-requests/{id}/cancel` | Buyer | `{ reason? }` | `CustomerDetail` | only in first 7 working statuses; `409 INVALID_STATUS_TRANSITION` |
| POST | `/selling-requests/{id}/attachments` | Buyer | multipart `file`; query `attachmentType?` | 201 `AttachmentResponse` | `409 ATTACHMENT_NOT_ALLOWED`, `400 INVALID_ATTACHMENT_TYPE` |
| GET | `/selling-requests/{id}/attachments/{attachmentId}/download` | Buyer | — | file bytes | own request |
| DELETE | `/selling-requests/{id}/attachments/{attachmentId}` | Buyer | — | 204 | active statuses only |

### 1.8 Homepage content and media (`revocart-operations-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/homepage` | User | — | `SectionResponse[]` (active sections and items) | gateway requires token (not public) |
| GET | `/homepage/banners` | User | — | `BannerResponse[]` (active) | gateway requires token |
| GET | `/homepage/campaigns` | User | — | `CampaignResponse[]` (active) | gateway requires token |
| GET | `/media/{id}/content` | Public | — | binary (inline) | public at gateway for `GET /media/*/content` |

### 1.9 Support, returns, warranty, notification preferences (`revocart-support-notification-service`)

| Method | Path | Auth | Request/query | Success response | Notes |
| --- | --- | --- | --- | --- | --- |
| GET | `/support/tickets` | Buyer | `status?, page=0, size=10` | `PageResponse<TicketSummary>` | own tickets |
| POST | `/support/tickets` | Buyer | `{ subject, category ORDER\|PAYMENT\|SELLING\|ACCOUNT\|PRODUCT\|OTHER, description }` | 201 `TicketDetail { id, ticketReference, userId, subject, category, description, status, createdAt, updatedAt, resolvedAt, messages[] }` | `400 INVALID_TICKET_CATEGORY` |
| GET | `/support/tickets/{id}` | Buyer | — | `TicketDetail` | `404 TICKET_NOT_FOUND` |
| POST | `/support/tickets/{id}/messages` | Buyer | `{ message }` | `TicketDetail` | `409 TICKET_CLOSED` |
| GET | `/return-policies/effective` | User | `categoryId` (required), `date?` | `ReturnPolicyResponse` | gateway requires token; `404 RETURN_POLICY_NOT_FOUND` |
| POST | `/returns` | Buyer | `CreateReturnRequest { orderId, returnMethod STORE_HANDOVER\|HOME_PICKUP, pickupAddress, reason, items[{orderItemId, productId, categoryId, quantity}] }` | 201 `ReturnDetail` | errors listed in module M08; `409 RETURN_NOT_ALLOWED`, `RETURN_POLICY_NOT_FOUND`, `RETURN_WINDOW_EXPIRED`, `PARTIAL_RETURN_NOT_ALLOWED`, `FULL_RETURN_NOT_ALLOWED`, `RETURN_QUANTITY_EXCEEDED` |
| GET | `/returns` | Buyer | `page=0, size=20` | page map (`content`, paging) | own returns |
| GET | `/returns/{id}` | Buyer | — | `ReturnDetail` | `404 RETURN_NOT_FOUND` |
| POST | `/returns/{id}/cancel` | Buyer | — | `ReturnDetail` | `409 RETURN_NOT_CANCELLABLE` |
| GET | `/warranty/entitlements` | Buyer | — | `EntitlementResponse[]` | own entitlements |
| POST | `/warranty/claims` | Buyer | `{ entitlementId, issueDescription }` | 201 `ClaimDetail` | `404 ENTITLEMENT_NOT_FOUND`, `409 WARRANTY_EXPIRED`, `409 OPEN_WARRANTY_CLAIM_EXISTS` |
| GET | `/warranty/claims` | Buyer | `page=0, size=20` | page map | own claims |
| GET | `/warranty/claims/{id}` | Buyer | — | `ClaimDetail` | `404 WARRANTY_CLAIM_NOT_FOUND` |
| GET | `/warranty/policies/effective` | User | `categoryId` (required), `date?` | `PolicyResponse` | gateway requires token |
| GET | `/notifications/preferences` | Buyer/User | — | `PreferenceResponse[]` | buyer or admin |
| PUT | `/notifications/preferences` | Buyer/User | `{ eventCategory, channel, enabled }` | `PreferenceResponse` | buyer or admin |

---

## 2. Admin endpoints

All paths below are under `/api/v1/admin/...` and require `ROLE_ADMIN` at the gateway plus the module permission set (any one of) unless noted. Success is `200` JSON unless marked `201` or `204`. Field-level details for complex request bodies follow the DTO names in section 3.

### 2.1 Identity (permission set IDENTITY_ADMIN)

| Method | Path | Required permission | Request / query | Response/status |
| --- | --- | --- | --- | --- |
| POST | `/staff-users` | `IDENTITY_STAFF_CREATE` | `CreateStaffUserRequest` | 201 created staff user |
| PUT | `/users/{userId}/permissions` | `IDENTITY_PERM_MANAGE` | `UpdateUserPermissionsRequest` | updated permissions |
| POST | `/users/{userId}/permission-groups/{groupId}` | `IDENTITY_PERM_MANAGE` | path vars | user permission groups |
| POST | `/users/{userId}/status` | `IDENTITY_USER_STATUS` | `UpdateUserStatusRequest` | updated user |
| POST | `/users/{userId}/unlock` | `IDENTITY_USER_STATUS` | — | 204 |
| GET | `/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_READ` | roleCode `ADMIN\|BUYER` | role permissions |
| PUT | `/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_MANAGE` | `UpdateRolePermissionsRequest` | role permissions |
| GET | `/permissions` | ROLE_ADMIN + token (see controller) | — | permission catalogue |
| GET | `/permission-catalogue/version` | ROLE_ADMIN + token | — | version |
| POST | `/super-admin/sessions/invalidate` | ROLE_ADMIN + token | — | session invalidation result |
| GET | `/customers` | `IDENTITY_ADMIN` | `query?, status?, page=0, size=20` | page of `CustomerSummary` |
| GET | `/outbox-events/failed` | `IDENTITY_OUTBOX_READ` | Spring pageable (`page, size, sort`) | Spring `Page` of `OutboxEventSummaryResponse` |
| GET | `/outbox-events/{eventId}` | `IDENTITY_OUTBOX_READ` | — | event detail |
| POST | `/outbox-events/{eventId}/replay` | `IDENTITY_OUTBOX_REPLAY` | — | replay result |

### 2.2 Catalog and search (permission set CATALOG_ADMIN)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/products` | `query, category, brand, productType, status, sort=newest, page=0, size=20` | page of product |
| GET | `/products/stats` | — | stats map |
| POST | `/products` | `ProductRequest` | 201 created product; `INVALID_PRODUCT_TYPE`, `INVALID_PRICE` |
| PUT | `/products/{id}` | `ProductRequest` | updated product; `404 PRODUCT_NOT_FOUND` |
| GET | `/attributes` | — | attribute list |
| POST | `/attributes` | `AttributeRequest` | 201 created attribute |
| GET | `/products/{id}/attributes` | — | attribute values map |
| PUT | `/products/{id}/attributes` | `{ attributeName: value }` map | updated attributes |
| GET | `/products/{id}/variants` | — | `VariantResponse[]` |
| POST | `/products/{id}/variants` | `VariantRequest` | 201 variant |
| PUT | `/products/variants/{variantId}` | `VariantRequest` | updated variant |
| GET | `/products/{id}/media` | — | `ProductMediaResponse[]` |
| POST | `/products/{id}/media` | `ProductMediaRequest` | 201 media record |
| PATCH | `/products/{id}/media/{mediaId}/primary` | — | updated media list |
| DELETE | `/products/{id}/media/{mediaId}` | — | 204 |
| GET | `/recommendation-rules` | — | rules |
| POST | `/recommendation-rules` | `RecommendationRuleRequest` | 201 rule |
| PATCH | `/recommendation-rules/{id}/active` | body map (active flag) | updated rule |

### 2.3 Inventory (permission set INVENTORY_ADMIN)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/inventory/devices` | `status, sourceType, conditionGrade, query?, page?, size?` | page of `DeviceSummary`; `400 INVALID_STATUS_FILTER\|INVALID_SOURCE_FILTER\|INVALID_CONDITION_FILTER` |
| GET | `/inventory/devices/{id}` | — | device detail; `404 INVENTORY_DEVICE_NOT_FOUND` |
| GET | `/inventory/stats` | — | status counts/stats |
| POST | `/inventory/supplier-stock` | supplier stock request DTO | created devices/stock |
| POST | `/inventory/devices/{id}/inspection` | inspection request | device detail |
| POST | `/inventory/devices/{id}/quality-checks` | quality check request | device detail |
| POST | `/inventory/devices/{id}/refurbishment/start` | request/optional | device detail |
| POST | `/inventory/devices/{id}/refurbishment/complete` | request/optional | device detail |
| POST | `/inventory/devices/{id}/approve` | request/optional | device detail |
| POST | `/inventory/devices/{id}/scrap` | request/optional | device detail |
| POST | `/inventory/devices/{id}/move` | move request | device detail |
| GET | `/inventory/warehouses` | — | warehouses |
| POST | `/inventory/warehouses` | warehouse request | 201 warehouse; `INVALID_LOCATION_TYPE`, `STORE_REFERENCE_NOT_ALLOWED`, `WAREHOUSE_CODE_EXISTS` |
| POST | `/inventory/warehouses/{id}/store-mapping` | store mapping request | mapped warehouse; `LOCATION_NOT_A_STORE`, `STORE_ALREADY_MAPPED`, `WAREHOUSE_NOT_FOUND` |
| GET | `/inventory/stock` | `query?, page?, size?` | stock page |
| GET | `/inventory/stock/low-stock` | — | low stock items |
| POST | `/inventory/stock/receipts` | stock receipt request | created receipt; `STOCK_ITEM_NOT_FOUND` |
| POST | `/inventory/stock/adjustments` | adjustment request | adjusted stock |
| POST | `/inventory/stock/transfers` | transfer request | transfer result; `INSUFFICIENT_STOCK`, `STOCK_TRANSFER_FAILED` |
| PUT | `/inventory/stock/thresholds` | threshold request | updated config; `INVALID_LOW_STOCK_THRESHOLD` |
| GET | `/inventory/stock/product-configs/{catalogProductId}` | — | product config; `404 INVENTORY_PRODUCT_CONFIG_NOT_FOUND` |
| PUT | `/inventory/stock/product-configs/{catalogProductId}` | config request | updated config; `INVALID_INVENTORY_MODEL` |

### 2.4 Pricing and promotions (permission set PRICING_ADMIN)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/pricing/tax-configurations` | — | tax configs |
| POST | `/pricing/tax-configurations` | tax request | 201 tax config |
| PATCH | `/pricing/tax-configurations/{id}/active` | active flag | updated config |
| GET | `/pricing/gst-configuration` | — | GST registration |
| PUT | `/pricing/gst-configuration` | GST request | updated GST config |
| GET | `/promotions/coupons` | — | coupon list |
| POST | `/promotions/coupons` | `CouponRequest` | 201 coupon |
| PATCH | `/promotions/coupons/{id}/active` | active flag | updated coupon |
| GET | `/promotions/rules` | — | promo rules |
| POST | `/promotions/rules` | `PromotionRequest` | 201 rule |
| PATCH | `/promotions/rules/{id}/active` | active flag | updated rule |
| GET | `/pricing/shipping-zones` | — | zones |
| POST | `/pricing/shipping-zones` | zone request | 201 zone |
| GET | `/pricing/shipping-rates` | — | rates |
| POST | `/pricing/shipping-rates` | rate request | 201 rate |

### 2.5 Orders, fulfillment, invoices (permission set ORDER_ADMIN)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/orders` | `status?, query?, page=0, size=10` | page of `OrderSummary` |
| GET | `/orders/{id}` | — | `OrderResponse`; `404 ORDER_NOT_FOUND` |
| POST | `/orders/{id}/status` | `UpdateStatusRequest { status, note? }` | updated order; `409 INVALID_ORDER_TRANSITION` |
| GET | `/orders/{orderId}/shipments` | — | shipments |
| POST | `/orders/{orderId}/shipments` | shipment request | 201 shipment; `409 INVALID_ORDER_TRANSITION` |
| POST | `/orders/shipments/{shipmentId}/status` | status request | updated shipment; `400 INVALID_SHIPMENT_STATUS`, `409 INVALID_SHIPMENT_TRANSITION` |
| GET | `/orders/{orderId}/cancellations` | — | cancellations |
| POST | `/orders/{orderId}/cancel-items` | `CancelItemsRequest` | updated order |
| POST | `/orders/cancellations/{cancellationId}/refund` | — | cancellation/refund result |
| GET | `/orders/{orderId}/invoice` | — | invoice data |
| POST | `/orders/{orderId}/invoice` | invoice request | 201 invoice |
| GET | `/invoices` | `query?, page?, size?` | page of invoices |
| GET | `/invoices/{invoiceId}` | — | invoice detail |
| POST | `/invoices/{invoiceId}/cancel` | — | cancelled invoice |
| POST | `/invoices/{invoiceId}/credit-notes` | credit note request | 201 credit note |
| POST | `/invoices/{invoiceId}/debit-notes` | debit note request | 201 debit note |
| GET | `/gst/reports/summary` | `from?, to?` | GST summary |

### 2.6 Payments (permission set PAYMENT_ADMIN)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/payments` | `type=PURCHASE\|SELLING&status=&query=&page=&size=` | page of `AdminPaymentRow`; `400 INVALID_PAYMENT_TYPE` |
| POST | `/payments/{paymentId}/refunds` | Header `Idempotency-Key?`; refund request `{ amount, reason? }` | 201 refund; `404 PAYMENT_NOT_FOUND` |
| GET | `/payments/refunds` | `status?, paymentId?, page?, size?` | page of refunds |
| PATCH | `/payments/refunds/{refundId}/status` | `UpdateRefundStatusRequest { status, note? }` | refund; `404 REFUND_NOT_FOUND` |
| GET | `/payments/audit` | `query?, page?, size?` | audit rows |
| GET | `/payments/reconciliation` | — | reconciliation totals/counts |

### 2.7 Operations: stores, selling requests, appointments (permission set STORE_OPS_ADMIN)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/stores` | `query?, page?, size?` | stores page |
| GET | `/stores/{id}` | — | store |
| POST | `/stores` | `StoreRequest` | 201 store |
| PUT | `/stores/{id}` | `StoreRequest` | updated store |
| GET | `/selling-requests` | `status?, visitType?, query?, page?, size?` | page of `AdminSummary` |
| GET | `/selling-requests/{id}` | — | `AdminDetail` (timeline, attachments, allowed next generic statuses) |
| POST | `/selling-requests/{id}/status` | `StatusUpdateRequest { status, note?, customerVisibleMessage?, internalNote? }` | updated detail; `400 DEDICATED_ACTION_REQUIRED`, `409 INVALID_STATUS_TRANSITION` |
| POST | `/selling-requests/{id}/notes` | `NotesRequest { internalNotes?, customerVisibleMessage? }` | updated detail |
| POST | `/selling-requests/{id}/messages` | `MessageRequest { message, visibility }` | updated detail; `400 INVALID_VISIBILITY` |
| POST | `/selling-requests/{id}/schedule` | `ScheduleRequest { scheduledStart, scheduledEnd, storeId, notes? }` | updated detail; `INVALID_VISIT_TYPE`, `VALIDATION_FAILED` |
| POST | `/selling-requests/{id}/inspection/start` | optional note | updated detail; only from allowed statuses |
| POST | `/selling-requests/{id}/inspection/complete` | `CompleteInspectionRequest { result, findings, tests{}, photos[], customerVisibleMessage, internalNotes }` | updated detail |
| POST | `/selling-requests/{id}/collect` | `CollectRequest { receiptReference, notes? }` | updated detail |
| POST | `/selling-requests/{id}/payment/initiate` | — | updated detail |
| POST | `/selling-requests/{id}/payment/record` | `RecordPaymentRequest { outcome, method, reference, failureReason? }` | updated detail |
| POST | `/selling-requests/{id}/inventory-intake` | — | intake result; `409 INVENTORY_INTAKE_ALREADY_CREATED`, `409 INVALID_STATUS_TRANSITION` |
| GET | `/selling-requests/{id}/corrections` | — | correction list |
| POST | `/selling-requests/{id}/corrections` | correction request | 201 correction |
| POST | `/selling-requests/{id}/attachments` | multipart `file`, query `attachmentType?` | 201 attachment |
| GET | `/selling-requests/{id}/attachments/{attachmentId}/download` | — | file bytes |
| DELETE | `/selling-requests/{id}/attachments/{attachmentId}` | — | 204 |
| GET | `/selling-requests/reports/acquisition` | `from?, to?, status?, format=pdf\|xlsx` | file bytes (`Content-Disposition: attachment`) |
| GET | `/appointments` | `status?, storeId?, date?, page?, size?` | appointments page |
| GET | `/appointments/{id}` | — | appointment |
| PATCH | `/appointments/{id}/reschedule` | `ScheduleRequest` | updated; `409 OUTSIDE_STORE_HOURS`, `SLOT_UNAVAILABLE`, `CUSTOMER_APPOINTMENT_CONFLICT`, `INVALID_VISIT_TYPE` |
| PATCH | `/appointments/{id}/status` | `UpdateStatusRequest` | updated; `404 APPOINTMENT_NOT_FOUND` |

Inspection checklist endpoints live under `/inspection-checklists` (same STORE_OPS_ADMIN permission):
- `GET /admin/inspection-checklists`, `POST /admin/inspection-checklists` (`ChecklistRequest { categoryId, name, items[] }`, 201), `GET /admin/inspection-checklists/{id}`, `PATCH /admin/inspection-checklists/{id}/active`, `GET /admin/inspection-checklists/active`.
- Selling request inspections: `GET /admin/selling-requests/{id}/inspections`, `POST /admin/selling-requests/{id}/inspections`.

### 2.8 Operations: marketplace, homepage, media, shipping, procurement (STORE_OPS_ADMIN unless noted)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/marketplace` | — | summary map; ROLE_ADMIN only (no permission code) |
| POST | `/marketplace/repairs/{id}` | action body | action result; ROLE_ADMIN only |
| POST | `/marketplace/stores/{id}` | action body | action result; ROLE_ADMIN only |
| POST | `/marketplace/offers/{id}` | action body | action result; ROLE_ADMIN only; no offer workflow exists |
| POST | `/media` | multipart `file`; query `title?, altText?, category?, visibility=PUBLIC` | 201 media |
| GET | `/media` | `query?, page?, size?` | media page map |
| GET | `/media/{id}` | — | media detail |
| PUT | `/media/{id}` | media update request | updated media |
| PATCH | `/media/{id}/active` | active flag | updated media |
| DELETE | `/media/{id}` | — | 204 |
| GET | `/homepage/banners` | — | banners |
| POST | `/homepage/banners` | `BannerRequest` | 201 banner |
| PUT | `/homepage/banners/{id}` | `BannerRequest` | updated banner |
| PATCH | `/homepage/banners/{id}/active` | active flag | updated banner |
| GET | `/homepage/campaigns` | — | campaigns |
| POST | `/homepage/campaigns` | `CampaignRequest` | 201 campaign |
| PUT | `/homepage/campaigns/{id}` | `CampaignRequest` | updated campaign |
| PATCH | `/homepage/campaigns/{id}/active` | active flag | updated campaign |
| GET | `/homepage/sections` | — | sections |
| POST | `/homepage/sections` | `SectionRequest` | 201 section |
| PUT | `/homepage/sections/{id}` | `SectionRequest` | updated section |
| PATCH | `/homepage/sections/{id}/active` | active flag | updated section |
| POST | `/homepage/sections/{id}/items` | `SectionItemRequest` | 201 item |
| DELETE | `/homepage/sections/{sectionId}/items/{itemId}` | — | 204 |
| PATCH | `/homepage/sections/{sectionId}/items/{itemId}/active` | active flag | updated item |
| GET | `/shipping/couriers` | — | couriers |
| POST | `/shipping/couriers` | `CourierProviderRequest` | 201 courier; `COURIER_CODE_EXISTS` |
| GET | `/shipping/couriers/{id}` | — | courier |
| PUT | `/shipping/couriers/{id}` | `CourierProviderRequest` | updated courier |
| PATCH | `/shipping/couriers/{id}/active` | active flag | updated courier |
| GET | `/shipping/couriers/{id}/regions` | — | regions |
| POST | `/shipping/couriers/{id}/regions` | `CourierRegionRequest { state, city, pincodePrefix, baseCost, etaMinDays, etaMaxDays }` | 201 region |
| GET | `/shipping/courier-regions` | `state?, city?, pincode?, page?, size?` | regions page |
| PATCH | `/shipping/courier-regions/{regionId}/active` | active flag | updated region |
| POST | `/shipping/couriers/select` | `CourierSelectionRequest` | selection result; `COURIER_PROVIDER_INACTIVE`, `NO_COURIER_AVAILABLE` |
| POST | `/shipping/tracking` | `TrackingUpdateRequest { shipmentId, courierCode?, trackingNumber?, status, location?, remarks?, eventTime? }` | 201 tracking event; `INVALID_TRACKING_STATUS`, `INVALID_TRACKING_SOURCE` |
| GET | `/shipping/tracking` | `shipmentId?, courierCode?, page?, size?` | tracking events |
| GET | `/suppliers` | `query?, page?, size?` | suppliers page |
| POST | `/suppliers` | `SupplierRequest { supplierCode, name, contactPerson, email, phone, address, gstin, paymentTerms, notes }` | 201 supplier; `SUPPLIER_CODE_EXISTS` |
| GET | `/suppliers/{id}` | — | supplier; `404 SUPPLIER_NOT_FOUND` |
| PUT | `/suppliers/{id}` | `SupplierRequest` | updated; `SUPPLIER_INACTIVE` |
| PATCH | `/suppliers/{id}/active` | active flag | updated |
| GET | `/suppliers/{id}/history` | — | history |
| GET | `/purchase-orders` | `supplierId?, status?, poId?, page?, size?` | PO page map |
| POST | `/purchase-orders` | `PurchaseOrderRequest { supplierId, currency, shippingAmount, expectedDelivery, warehouseId, notes, items[] }` | 201 PO; `INVALID_DATE`, `INVALID_PAYMENT_METHOD` not here; supplier validation errors |
| GET | `/purchase-orders/{id}` | — | PO detail; `404 PURCHASE_ORDER_NOT_FOUND` |
| POST | `/purchase-orders/{id}/approve` | — | approved PO; `409 INVALID_PO_TRANSITION` (only DRAFT) |
| POST | `/purchase-orders/{id}/cancel` | — | cancelled PO; `409 INVALID_PO_TRANSITION`, `409 PO_HAS_RECEIPTS` |
| POST | `/purchase-orders/{id}/receipts` | `ReceiveRequest { idempotencyKey, notes, items[] }` | 201 receipt; `409 IDEMPOTENCY_KEY_REUSED`, `RECEIPT_QUANTITY_EXCEEDED` |
| GET | `/purchase-orders/{id}/receipts` | — | receipts |
| GET | `/purchase-order-receipts/{receiptId}` | — | receipt detail; `404 RECEIPT_NOT_FOUND` |
| GET | `/supplier-payments` | `supplierId?, poId?, status?` | supplier payments |
| POST | `/supplier-payments` | `SupplierPaymentRequest { supplierId, purchaseOrderId, amount, currency, method, providerReference, paidAt, notes }` | 201 payment; `SUPPLIER_MISMATCH`, `INVALID_PAYMENT_METHOD` |
| POST | `/supplier-payments/{id}/reconcile` | — | reconciled; `409 PAYMENT_FAILED`, `404 SUPPLIER_PAYMENT_NOT_FOUND` |
| GET | `/procurement/reports` | `from?, to?` | procurement report |

### 2.9 Support, returns, warranty, notifications (permission set SUPPORT_ADMIN; controller requires `ROLE_ADMIN` and any one)

| Method | Path | Request / query | Response/status |
| --- | --- | --- | --- |
| GET | `/support/tickets` | `status?, query?, page?, size?` | page of ticket summaries |
| GET | `/support/tickets/{id}` | — | `TicketDetail` |
| PATCH | `/support/tickets/{id}/status` | `UpdateStatusRequest { status OPEN\|IN_PROGRESS\|RESOLVED\|CLOSED, note? }` | updated ticket; `400 INVALID_TICKET_STATUS`, `409 INVALID_TICKET_TRANSITION` |
| POST | `/support/tickets/{id}/messages` | `{ message, internal? }` | updated ticket; `409 TICKET_CLOSED` |
| GET | `/return-policies` | `categoryId?` | return policies |
| POST | `/return-policies` | `ReturnPolicyRequest { categoryId, effectiveFrom, effectiveTo, returnWindowDays, fullRefundAllowed, partialRefundAllowed, restockingFeePercent, policyText }` | 201 policy |
| POST | `/return-policies/{id}/active` | active flag | updated |
| GET | `/returns` | `status?, orderId?, page?, size?` | returns page map |
| GET | `/returns/{id}` | — | `ReturnDetail` |
| POST | `/returns/{id}/pickup` | `SchedulePickupRequest { pickupScheduledAt, pickupAddress? }` | updated; `409 INVALID_RETURN_TRANSITION` |
| POST | `/returns/{id}/received` | — | updated; `409 INVALID_RETURN_TRANSITION` |
| POST | `/returns/{id}/inspections` | `{ outcome PASSED\|FAILED\|NEEDS_FURTHER_REVIEW, notes?, ... }` | updated; `400 INVALID_INSPECTION_OUTCOME` |
| POST | `/returns/{id}/decision` | `DecisionRequest { decision APPROVE\|REJECT, note? }` | updated; `409 INSPECTION_REQUIRED`, `400 INVALID_RETURN_DECISION` |
| POST | `/returns/{id}/refund` | — | updated; `409 REFUND_NOT_READY`, `REFUND_ALREADY_COMPLETED`, `REFUND_NOT_FOUND`, `404 PAYMENT_NOT_FOUND` |
| GET | `/warranty/policies` | `categoryId?` | policies |
| POST | `/warranty/policies` | `PolicyRequest` | 201 policy |
| POST | `/warranty/policies/{id}/active` | active flag | updated policy |
| GET | `/warranty/claims` | `status?, page?, size?` | claims page map |
| GET | `/warranty/claims/{id}` | — | `ClaimDetail` |
| POST | `/warranty/claims/{id}/appointments` | `AppointmentRequest { mode, scheduledAt, storeId?, pickupAddress?, notes? }` | updated; `400 INVALID_APPOINTMENT_MODE` |
| POST | `/warranty/claims/{id}/inspection` | `InspectionRequest { outcome, notes?, ... }` | updated; `409 INVALID_CLAIM_TRANSITION`, `400 INVALID_INSPECTION_OUTCOME` |
| POST | `/warranty/claims/{id}/resolution` | `ResolutionRequest { resolution REPAIR\|REPLACEMENT\|REFUND\|REJECTION, notes, additionalChargeAmount, refundAmount }` | updated; `409 INSPECTION_REQUIRED`, `400 INVALID_RESOLUTION`, `ADDITIONAL_CHARGE_NOT_ALLOWED` |
| POST | `/warranty/claims/{id}/additional-charge` | `{ status PENDING\|PAID\|WAIVED }` | updated; `400 INVALID_CHARGE_STATUS`, `409 ADDITIONAL_CHARGE_NOT_REQUIRED`, `409 ADDITIONAL_CHARGE_NOT_ALLOWED` |
| POST | `/warranty/claims/{id}/refund` | — | updated; `409 REFUND_NOT_READY`, `409 REFUND_AMOUNT_REQUIRED` |
| POST | `/warranty/claims/{id}/cost` | `CostRequest { costAmount >= 0, costNotes }` | updated; validation |
| POST | `/warranty/claims/{id}/close` | — | updated; `409 CLAIM_NOT_CLOSABLE` |
| GET | `/warranty/reports` | `from?, to?` | report |
| GET | `/notifications/templates` | `channel?, design?, active?, page?, size?` | templates |
| POST | `/notifications/templates` | `TemplateRequest` | 201 template |
| GET | `/notifications/templates/{id}` | — | template |
| PUT | `/notifications/templates/{id}` | `TemplateRequest` | updated |
| PATCH | `/notifications/templates/{id}/active` | active flag | updated |
| GET | `/notifications/templates/{id}/versions` | — | versions |
| GET | `/notifications/templates/{id}/audit` | — | audit list |
| GET | `/notifications/recipients` | — | recipients |
| PUT | `/notifications/recipients` | `AdminRecipientRequest { eventCategory, email, mobile }` | updated recipients; at least one contact required |
| GET | `/notification-delivery-logs` | `status?, channel?, eventCategory?, page?, size?` | logs page |
| GET | `/notification-delivery-logs/{id}` | — | log detail |
| POST | `/notification-delivery-logs/{id}/retry` | — | retry result |

### 2.10 Reporting (permission set REPORTING_ADMIN)

| Method | Path | Request / query | Response |
| --- | --- | --- | --- |
| GET | `/analytics/overview` | — | overview summary |
| GET | `/analytics/customers` | — | customer analytics |
| GET | `/analytics/catalog` | — | catalog analytics |
| GET | `/analytics/inventory` | — | inventory analytics |
| GET | `/analytics/orders` | — | order analytics |
| GET | `/analytics/payments` | — | payment analytics |
| GET | `/analytics/acquisitions` | — | acquisition analytics |
| GET | `/analytics/support` | — | support analytics |
| GET | `/analytics/notifications` | — | notification analytics |
| GET | `/reports/overview` | — | report overview |
| GET | `/reports/{reportType}` | `from?, to?` | report data |
| GET | `/reports/snapshots/history` | `reportType?, from?, to?, page?, size?` | snapshot history |
| GET | `/reports/{reportType}/export` | `format=pdf\|xlsx` | file bytes (`Content-Disposition: attachment`) |

---

## 3. Common request/response DTO notes

Exact field types and required rules are enforced by Bean Validation annotations and service checks. The summary below covers the main DTOs used by frontend forms; names match Java records in source.

- `CheckoutRequest`: nested `ShippingAddressRequest { fullName, phone, line1, line2, city, state, pincode }`; fields `couponCode`, `fulfillmentMode`, `storeId`, `paymentMethod`, `pickupContactName`, `pickupContactPhone`.
- `CheckoutPreviewResponse`: totals, tax split (`taxAmount`, `cgstAmount`, `sgstAmount`, `igstAmount`), coupon fields, shipping zone/eta, fulfillment mode.
- `OrderResponse`: includes `items[]`, `timeline[]`, `shippingAddress`, tax/discount fields, `fulfillmentMode`, `storeId`, `paymentStatus`, `refundStatus`.
- `PurchasePaymentResponse`: `id, orderId, amount, currency, status, method, gatewayOrderId, razorpayKeyId, failureReason, ...`.
- `RefundResponse`: `id, paymentId, orderId, amount, currency, reason, status, gatewayRefundId, ...`.
- `ReturnDetail`: return header, items, pickup info, inspection, decision, refund status, timeline/messages as returned.
- `ClaimDetail`: claim header, entitlement/order info, appointment, inspection, resolution, charges, costs, events.
- `CreateSellingRequest`: device category/brand/model/variant/storage/purchaseYear/imeiSerial, conditionChecklist object, accessories array, customerNotes, visitType, preferred store/time, address, customer contact.
- `ProductRequest`: product fields; `ProductResponse` listed in §1.2.
- `SearchRequest`: query/filter fields plus `attributes` map and `sort`, `page`, `size`.
- `TemplateRequest`: `templateKey, name, channel EMAIL|SMS|IN_APP, eventCategory, subjectTemplate, bodyTemplate, critical?, active?, changeNote?`.
- `CouponRequest`, `PromotionRequest`, `TaxConfigurationRequest`, `ShippingZoneRequest`, `ShippingRateRequest`, `GstRegistrationRequest`: pricing admin payloads.
- `CreateStaffUserRequest`, `UpdateUserPermissionsRequest`, `UpdateRolePermissionsRequest`, `UpdateUserStatusRequest`: identity admin payloads.
- `StoreRequest`, `BannerRequest`, `CampaignRequest`, `SectionRequest`, `SectionItemRequest`, `MediaContentRequest`, `InspectionChecklistRequest`: operations admin payloads. Open Swagger or the controller DTO for each field list.

## 4. Error code quick reference (frontend-facing)

| Area | Common codes |
| --- | --- |
| Gateway/shared | `UNAUTHORIZED` (401), `FORBIDDEN` (403), rate limit 429 |
| Identity | `VALIDATION_FAILED`, `AUTH_INVALID_CREDENTIALS`, `AUTH_ACCOUNT_LOCKED` (423), OTP errors, duplicate account conflict |
| Catalog | `PRODUCT_NOT_FOUND`, `INVALID_PRODUCT_TYPE`, `INVALID_PRICE`, `VALIDATION_FAILED` |
| Inventory | `INVENTORY_DEVICE_NOT_FOUND`, `INVALID_STATUS_FILTER`, `INVALID_SOURCE_FILTER`, `INVALID_CONDITION_FILTER`, `INVALID_LOCATION_TYPE`, `STORE_REFERENCE_NOT_ALLOWED`, `WAREHOUSE_CODE_EXISTS`, `WAREHOUSE_NOT_FOUND`, `LOCATION_NOT_A_STORE`, `STORE_ALREADY_MAPPED`, `INVALID_INVENTORY_MODEL`, `INVALID_LOW_STOCK_THRESHOLD`, `STOCK_ITEM_NOT_FOUND`, `INSUFFICIENT_STOCK`, `STOCK_TRANSFER_FAILED`, `INVENTORY_PRODUCT_CONFIG_NOT_FOUND`, `RESERVATION_STOCK_MISMATCH` |
| Pricing/checkout | `IDEMPOTENCY_KEY_REUSED`, `ORDER_IN_PROGRESS`, address/store validation codes from DTO (`VALIDATION_FAILED`) |
| Orders | `ORDER_NOT_FOUND`, `INVALID_ORDER_TRANSITION`, `INVALID_SHIPMENT_STATUS`, `INVALID_SHIPMENT_TRANSITION`, `SHIPMENT_NOT_FOUND`, `ORDER_ITEM_NOT_FOUND`, `CANCELLATION_NOT_FOUND`, `TAX_SPLIT_MISMATCH`, `DISCOUNT_EXCEEDS_SUBTOTAL`, `TOTAL_MISMATCH` |
| Payments | `INVALID_PAYMENT_METHOD`, `ORDER_NOT_FOUND`, `ORDER_NOT_PAYABLE`, `ORDER_ALREADY_PAID`, `IDEMPOTENCY_KEY_REUSED`, `NOT_ONLINE_PAYMENT`, `PAYMENT_ORDER_MISMATCH`, `PAYMENT_SIGNATURE_INVALID`, `PAYMENT_FAILED`, `PAYMENT_NOT_VERIFIABLE`, `PAYMENT_GATEWAY_MISMATCH`, `PAYMENT_GATEWAY_ORDER_MISMATCH`, `PAYMENT_AMOUNT_MISMATCH`, `PAYMENT_CURRENCY_MISMATCH`, `PAYMENT_NOT_CAPTURED`, `PAYMENT_GATEWAY_ERROR`, `PAYMENT_GATEWAY_UNAVAILABLE`, `WEBHOOK_SIGNATURE_INVALID`, `WEBHOOK_EVENT_ID_MISSING`, `WEBHOOK_EVENT_INVALID`, `PAYMENT_NOT_FOUND`, `REFUND_NOT_FOUND`, `INVALID_PAYMENT_TYPE`, `INVALID_PAYMENT_OUTCOME` |
| Operations | acquisition errors (`VALIDATION_FAILED`, `INVALID_VISIT_TYPE`, `VISIT_TIME_IN_PAST`, `INVALID_PURCHASE_YEAR`, `INVALID_EMAIL`, `SELLING_REQUEST_NOT_FOUND`, `INVALID_STATUS_TRANSITION`, `DEDICATED_ACTION_REQUIRED`, `ATTACHMENT_NOT_ALLOWED`, `INVALID_ATTACHMENT_TYPE`, `ATTACHMENT_NOT_FOUND`, `INVENTORY_INTAKE_ALREADY_CREATED`); appointment errors (`OUTSIDE_STORE_HOURS`, `SLOT_UNAVAILABLE`, `CUSTOMER_APPOINTMENT_CONFLICT`, `APPOINTMENT_NOT_FOUND`); media (`VALIDATION_FAILED`); courier (`COURIER_CODE_EXISTS`, `COURIER_PROVIDER_NOT_FOUND`, `COURIER_REGION_NOT_FOUND`, `COURIER_PROVIDER_INACTIVE`, `NO_COURIER_AVAILABLE`, `INVALID_TRACKING_STATUS`, `INVALID_TRACKING_SOURCE`); procurement (`SUPPLIER_CODE_EXISTS`, `SUPPLIER_NOT_FOUND`, `SUPPLIER_INACTIVE`, `INVALID_DATE`, `INVALID_PO_TRANSITION`, `PO_HAS_RECEIPTS`, `PURCHASE_ORDER_NOT_FOUND`, `RECEIPT_QUANTITY_EXCEEDED`, `RECEIPT_NOT_FOUND`, `IDEMPOTENCY_KEY_REUSED`, `SUPPLIER_MISMATCH`, `INVALID_PAYMENT_METHOD`, `PAYMENT_FAILED`, `SUPPLIER_PAYMENT_NOT_FOUND`) |
| Support/returns/warranty | `TICKET_NOT_FOUND`, `INVALID_TICKET_CATEGORY`, `INVALID_TICKET_STATUS`, `INVALID_TICKET_TRANSITION`, `TICKET_CLOSED`; `RETURN_POLICY_NOT_FOUND`, `RETURN_NOT_FOUND`, `VALIDATION_FAILED`, `INVALID_RETURN_METHOD`, `ORDER_NOT_FOUND`, `RETURN_NOT_ALLOWED`, `ORDER_ITEM_NOT_FOUND`, `INVALID_RETURN_QUANTITY`, `RETURN_QUANTITY_EXCEEDED`, `RETURN_WINDOW_EXPIRED`, `PARTIAL_RETURN_NOT_ALLOWED`, `FULL_RETURN_NOT_ALLOWED`, `RETURN_NOT_CANCELLABLE`, `INVALID_RETURN_TRANSITION`, `INVALID_INSPECTION_OUTCOME`, `INSPECTION_REQUIRED`, `INVALID_RETURN_DECISION`, `REFUND_ALREADY_COMPLETED`, `REFUND_NOT_READY`, `REFUND_NOT_FOUND`, `PAYMENT_NOT_FOUND`; `WARRANTY_POLICY_NOT_FOUND`, `ENTITLEMENT_EXISTS`, `ENTITLEMENT_NOT_FOUND`, `WARRANTY_EXPIRED`, `OPEN_WARRANTY_CLAIM_EXISTS`, `INVALID_APPOINTMENT_MODE`, `INVALID_CLAIM_TRANSITION`, `INVALID_RESOLUTION`, `ADDITIONAL_CHARGE_NOT_REQUIRED`, `ADDITIONAL_CHARGE_NOT_ALLOWED`, `INVALID_CHARGE_STATUS`, `REFUND_AMOUNT_REQUIRED`, `CLAIM_NOT_CLOSABLE`, `WARRANTY_CLAIM_NOT_FOUND`; notification/template validation codes (`VALIDATION_FAILED`, etc.) |
| Reporting | standard validation/403/404; business code from service for unknown report type |

## 5. Non-frontend endpoints (do not call from browser)

Internal/service-to-service or provider endpoints. Gateway denies `/api/v1/internal/**`; services check `X-Internal-Token` (compare with configured value; default local token in config). Webhooks are public at gateway but require provider signature/token.

### 5.1 Internal APIs (41 endpoints incl. webhooks/JWKS count below)

| Service | Method | Path | Protection |
| --- | --- | --- | --- |
| Identity | GET | `/internal/v1/identity/stats` | `X-Internal-Token` |
| Catalog | GET | `/internal/v1/catalog/stats` | `X-Internal-Token` |
| Catalog | GET | `/internal/v1/catalog/products/{id}` | `X-Internal-Token` |
| Inventory | GET | `/internal/v1/inventory/stats` | `X-Internal-Token` |
| Inventory | GET | `/internal/v1/inventory/availability/{catalogProductId}` | `X-Internal-Token` |
| Inventory | GET | `/internal/v1/inventory/stock` | `X-Internal-Token` |
| Inventory | POST | `/internal/v1/inventory/reservations` | `X-Internal-Token` |
| Inventory | GET | `/internal/v1/inventory/reservations/{reservationReference}` | `X-Internal-Token` |
| Inventory | POST | `/internal/v1/inventory/reservations/{reservationReference}/release` | `X-Internal-Token` |
| Inventory | POST | `/internal/v1/inventory/reservations/{reservationReference}/commit` | `X-Internal-Token` |
| Inventory | POST | `/internal/v1/inventory/supplier-stock` | `X-Internal-Token` |
| Inventory | POST | `/internal/v1/inventory/acquired-devices` | `X-Internal-Token` |
| Inventory | GET | `/internal/v1/inventory/acquired-devices/{sellingRequestId}` | `X-Internal-Token` |
| Pricing | GET | `/internal/v1/pricing/gst-configuration` | `X-Internal-Token` |
| Pricing | GET | `/internal/v1/pricing/tax-configurations` | `X-Internal-Token` |
| Pricing | GET | `/internal/v1/promotions/offers` | `X-Internal-Token` |
| Pricing | POST | `/internal/v1/promotions/offers/{id}/active` | `X-Internal-Token` |
| Orders | POST | `/internal/v1/orders` | `X-Internal-Token` |
| Orders | GET | `/internal/v1/orders/{id}` | `X-Internal-Token` |
| Orders | POST | `/internal/v1/orders/{id}/payment-confirmed` | `X-Internal-Token` |
| Orders | POST | `/internal/v1/orders/{id}/cancel` | `X-Internal-Token` |
| Orders | GET | `/internal/v1/orders/stats` | `X-Internal-Token` |
| Orders | GET | `/internal/v1/gst/reports/summary` | `X-Internal-Token` |
| Payments | GET | `/internal/v1/payments/stats` | `X-Internal-Token` |
| Payments | GET | `/internal/v1/payments/order-status` | `X-Internal-Token` |
| Payments | POST | `/internal/v1/selling-payments` | `X-Internal-Token` |
| Payments | GET | `/internal/v1/selling-payments` | `X-Internal-Token` |
| Payments | POST | `/internal/v1/payments/refunds` | `X-Internal-Token` |
| Operations | POST | `/internal/v1/appointments` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/appointments/by-request/{sellingRequestId}` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/appointments/stats` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/stores/{id}` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/stores/{id}/slots` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/selling-requests/stats` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/selling-requests/{id}` | `X-Internal-Token` |
| Operations | GET | `/internal/v1/procurement/stats` | `X-Internal-Token` |
| Support | POST | `/internal/v1/notifications` | `X-Internal-Token` |
| Support | GET | `/internal/v1/support/stats` | `X-Internal-Token` |
| Support | GET | `/internal/v1/notifications/stats` | `X-Internal-Token` |
| Support | GET | `/internal/v1/warranty/reports` | `X-Internal-Token` |
| Support | POST | `/internal/v1/warranty/entitlements` | `X-Internal-Token` |

### 5.2 Webhooks, keys and gateway-only

| Service | Method | Path | Protection |
| --- | --- | --- | --- |
| Payments | POST | `/api/v1/webhooks/payments/razorpay` | `X-Razorpay-Signature` |
| Operations | POST | `/api/v1/webhooks/shipping/{providerCode}` | `X-Webhook-Token` |
| Identity | GET | `/api/v1/auth/.well-known/jwks.json` | public key set (not UI) |
| Gateway | GET | `/v3/api-docs/ordered-swagger-config` | public Swagger helper |

Gateway route placeholders with no controller handlers (do not call): `/api/v1/admin/workforce/**`, `/api/v1/admin/search/**`, `/api/v1/webhooks/fulfillment/**`, `/api/v1/webhooks/notifications/**`, `/api/v1/pricing/products/**`.

## 6. Frontend integration rules

1. Use only gateway paths. Never call internal endpoints or service ports.
2. Send `Authorization: Bearer` on all paths not in the public list, including homepage, recommendations, effective policies, GST config and media listing.
3. Use `Idempotency-Key` on checkout and payment creation, and reuse it on retry of the same attempt.
4. Do not compute tax, shipping, discount or payment status in the UI; use preview and payment/order responses.
5. Treat 404/network failure on optional catalog content (recommendations, homepage) as hide-section, keep page usable.
6. Branch on `code`; display `message`; log `correlationId`.
7. On 401, run one shared refresh request, retry once, else clear session. On 429, read `Retry-After`.
8. Admin UI must hide actions when the user lacks the relevant permission code from `/users/me`.
