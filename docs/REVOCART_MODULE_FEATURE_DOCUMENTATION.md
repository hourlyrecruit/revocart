# RevoCart Backend — Module-wise Feature Documentation

Version: 1.0 (2026-12-30)
Scope: active backend source in `services/` and `infrastructure/`.
Audience: frontend developers and manual QA testers.

## 0. How to read this document

- This document is based on static inspection of controllers, services, repositories, DTOs, entities, security configuration, gateway configuration and Flyway migrations.
- No API call and no test was executed for this document set. Runtime behavior is **not** verified here. "IMPLEMENTED" means the code path, service logic and data access exist in source. It does not mean the flow was executed.
- "PARTIALLY IMPLEMENTED" means some code exists, but a needed part is missing or restricted.
- "NOT IMPLEMENTED" means no controller/source path exists for that feature.
- "NOT VERIFIED" means the code exists, but it depends on an external provider or runtime setting that was not checked.
- Only backend roles are documented. The public roles are `ADMIN` and `BUYER`. There is no `SELLER`, `PARTNER`, `TECHNICIAN` or `SUPPORT_STAFF` login role in the source. Staff work is done by users with the `ADMIN` role and specific permission codes (for example `REFURB_TECH`, `SUPPORT_READ`).
- Requests and responses use JSON unless marked otherwise. All frontend traffic goes through the gateway at `http://localhost:8080`. Paths below are shown with the `/api/v1` prefix unless they are internal.
- Detailed request/response field tables are in `docs/REVOCART_API_INTEGRATION_REFERENCE.md`.
- Frontend screen/component guidance is in `docs/REVOCART_FRONTEND_DEVELOPMENT_GUIDE.md`.
- Gaps and risks are in `docs/REVOCART_BACKEND_FEATURE_GAP_ANALYSIS.md`.

## 0.1 Feature summary

| Module | Services | Features | Implemented | Partial | Not implemented | Not verified |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| M01 Identity and Access Management | revocart-identity-service | 14 | 13 | 0 | 0 | 1 |
| M02 Catalog and Search | revocart-catalog-search-service | 15 | 11 | 0 | 4 | 0 |
| M03 Inventory and Refurbishment | revocart-inventory-refurb-service | 13 | 13 | 0 | 0 | 0 |
| M04 Pricing and Checkout | revocart-pricing-checkout-service | 14 | 12 | 0 | 2 | 0 |
| M05 Orders and Fulfillment | revocart-order-fulfillment-service | 14 | 12 | 0 | 2 | 0 |
| M06 Payments | revocart-payment-service | 11 | 9 | 0 | 1 | 1 |
| M07 Operations and Marketplace Administration | revocart-operations-service | 23 | 18 | 2 | 3 | 0 |
| M08 Support and Notifications | revocart-support-notification-service | 20 | 16 | 1 | 2 | 1 |
| M09 Reporting and Analytics | revocart-reporting-service | 5 | 4 | 0 | 1 | 0 |
| M10 API Gateway and Shared Infrastructure | revocart-gateway, revocart-eureka | 8 | 7 | 1 | 0 | 0 |
| **Total** | **9 business services + 2 infrastructure apps** | **137** | **115** | **4** | **16** | **3** |

## 0.2 Services and ports

| Service | Port | Responsibility |
| --- | ---: | --- |
| revocart-gateway | 8080 | Single entry point, routing, JWT validation, role checks, rate limits, CORS |
| revocart-eureka | 8761 | Service registry (default Spring Eureka port; gateway uses `lb://` URIs) |
| revocart-identity-service | 8081 | Accounts, OTP, login, tokens, roles, permissions, admin customers, outbox |
| revocart-catalog-search-service | 8083 | Products, categories, brands, search, variants, media records, attributes, recommendations, wishlist |
| revocart-inventory-refurb-service | 8084 | Serialized devices, warehouses, stock, reservations, refurbishment, quality approval, availability |
| revocart-pricing-checkout-service | 8085 | Cart, checkout preview and order creation saga, coupons, promotions, tax, shipping rates |
| revocart-order-fulfillment-service | 8086 | Orders, shipments, cancellations, invoices, credit/debit notes, GST report |
| revocart-payment-service | 8087 | Purchase payments (Razorpay + COD), refunds, selling payouts, webhook, reconciliation |
| revocart-operations-service | 8088 | Stores, repairs, selling requests, appointments, marketplace, homepage content, media, couriers, checklists, procurement |
| revocart-support-notification-service | 8089 | Support tickets, return policies and returns, warranty policies, entitlements, claims, notifications |
| revocart-reporting-service | 8090 | Admin analytics, business reports, snapshots, PDF/XLSX export |

---

# M01 Identity and Access Management

## A. Module overview

- **Purpose:** Create and secure user accounts, issue and rotate JWT tokens, and control admin permissions.
- **Business responsibilities:** Buyer registration, OTP verification, login, token refresh, logout, password reset, profile, account status, staff user administration, role/permission administration, admin outbox monitoring.
- **Supported roles:** Public (register, OTP, login, refresh, password reset), any signed-in user (`/users/me`, logout), `ADMIN` with permission codes for admin endpoints.
- **Main tables (migrations):** users, user_roles, refresh_tokens, otp_challenges, login_attempts / lockout columns, password_history, roles, permissions, role_permissions, user_permissions (direct allow/deny), permission_groups, user_permission_groups, outbox_events (names from inspected SQL; exact table names follow migration V1–V12).
- **Dependencies:** Redis for permission cache (`perm:effective:*`, TTL 300 s). Internal token for service-to-service identity stats. Outbox events consumed by other services.

## B. Feature inventory (14 features)

### M01-F01 Buyer registration — IMPLEMENTED
- Description: Creates an account with role `BUYER` and status `PENDING_VERIFICATION`, stores password history, and creates a registration OTP.
- Role: Public.
- Endpoint: `POST /auth/register`.
- Request: `RegisterRequest { fullName, email, phone, password, requestedRole }`.
- Validation: fullName 2–150, valid email, phone E.164 `^\+[1-9]\d{7,14}$`, password 8–128 at DTO layer and policy in service: min 12, upper + lower + digit + symbol, not found in breach list (`PasswordBreachService`). `requestedRole` limited to public roles (BUYER).
- Response: `RegisterResponse { userId, accountStatus, roles, message }` (201).
- Errors: `400 VALIDATION_FAILED`, `409 EMAIL_ALREADY_EXISTS`/duplicate phone as coded in repository/service.
- Source: `controller/AuthController.java`, `service/impl/AuthServiceImpl.java`, `dto/request/RegisterRequest.java`.

### M01-F02 OTP request and verify (buyer activation and login) — IMPLEMENTED (verification), otp delivery NOT VERIFIED
- Description: Issues a 6-digit OTP for `REGISTRATION`, `LOGIN` or `PASSWORD_RESET`; verifies and activates the account or returns tokens.
- Endpoints: `POST /auth/otp/request` (public), `POST /auth/otp/verify` (public).
- Request: `{ target, channel: EMAIL|SMS, purpose }`; verify `{ target, purpose, otpCode, deviceInfo? }`.
- Rules: TTL 10 minutes; max 5 attempts; resend cooldown 60 s. `devCode` is returned only when `REVOCART_OTP_EXPOSE_CODE=true` (not set in the local compose file, so the field is null locally).
- Errors: `400 VALIDATION_FAILED`, `429 OTP_RATE_LIMITED`/cooldown codes from service, `400 OTP_INVALID`/expired codes from service (see API error reference).
- Source: `AuthController`, `AuthServiceImpl`, `OtpRequest`, `OtpVerifyRequest`.
- Delivery of the OTP by a real email/SMS provider is not verified in this inspection (status NOT VERIFIED).

### M01-F03 Login, token refresh and logout — IMPLEMENTED
- Description: Password login returns access + refresh tokens and user info. Refresh rotates tokens. Logout revokes one session or all sessions.
- Endpoints: `POST /auth/login`, `POST /auth/token/refresh`, `POST /auth/logout` (logout needs a valid access token).
- Request: login `{ identifier, password, deviceInfo? }`; refresh `{ refreshToken }`; logout `{ refreshToken?, revokeAllSessions? }`.
- Response: `AuthTokenResponse { accessToken, refreshToken, tokenType, expiresInSeconds, user { userId, roles, isInternalStaff } }`; logout returns `204`.
- Errors: `401 AUTH_INVALID_CREDENTIALS`, `403` for non-active account, `401` for invalid refresh token.
- Source: `AuthController`, `AuthServiceImpl`, `JwtTokenProvider`.

### M01-F04 Login lockout — IMPLEMENTED
- Description: 5 failed password tries lock the account for 15 minutes.
- Rule/Error: locked login returns `423 AUTH_ACCOUNT_LOCKED`.
- Source: `AuthServiceImpl` login path (`Too many failed sign-in tries...`).
- Admin unlock: `POST /admin/users/{userId}/unlock` (`IDENTITY_USER_STATUS`, 204).

### M01-F05 Password reset with OTP — IMPLEMENTED
- Endpoints: `POST /auth/password-reset/request { email }`, `POST /auth/password-reset/confirm { target, otpCode, newPassword }`.
- Rule: new password 12–128 chars and same policy checks; returns `204`.
- Source: `AccountSecurityController`, `AccountSecurityServiceImpl`.

### M01-F06 Profile view and update — IMPLEMENTED
- Endpoints: `GET /users/me`, `PUT /users/me { fullName, phone }`.
- Response: `UserProfileResponse { userId, fullName, email, phone, accountStatus, isInternalStaff, roles[], permissions[{code, locationScope}], createdAt }`.
- Source: `UserController`, `UserProfileServiceImpl`.

### M01-F07 Admin staff user creation — IMPLEMENTED
- Endpoint: `POST /admin/staff-users`; permission `IDENTITY_STAFF_CREATE`; body `CreateStaffUserRequest` (staff fields + role/permissions per DTO). Returns created staff user (201).
- Source: `AdminController`, `AdminIdentityServiceImpl`.

### M01-F08 User permission update and permission group assignment — IMPLEMENTED
- Endpoints: `PUT /admin/users/{userId}/permissions` (`IDENTITY_PERM_MANAGE`), `POST /admin/users/{userId}/permission-groups/{groupId}` (`IDENTITY_PERM_MANAGE`).
- Rules: Direct permissions support allow/deny and location scope; effective permissions are cached in Redis (`perm:effective:*`, TTL 300 s). `SUPER_ADMIN` group is computed dynamically from all permissions. Token version is bumped on permission/role changes, which invalidates old tokens.
- Source: `AdminController`, `PermissionGroupServiceImpl`, `SecurityConfig`.

### M01-F09 Role permission read and replace — IMPLEMENTED
- Endpoints: `GET /admin/roles/{roleCode}/permissions` (`IDENTITY_ROLE_PERM_READ`), `PUT /admin/roles/{roleCode}/permissions` (`IDENTITY_ROLE_PERM_MANAGE`).
- Rules: `roleCode` is a `PublicRole` enum value (`ADMIN` or `BUYER`). Buyer role cannot receive permissions (buyer accounts are filtered to no permissions).
- Source: `AdminController`, `RolePermissionServiceImpl`.

### M01-F10 Permission catalogue and version — IMPLEMENTED
- Endpoints: `GET /admin/permissions`, `GET /admin/permission-catalogue/version`. Gateway requires a token; controllers are under `/admin/**` (gateway requires ROLE_ADMIN).
- Source: `AdminController`.

### M01-F11 User status update — IMPLEMENTED
- Endpoint: `POST /admin/users/{userId}/status` (`IDENTITY_USER_STATUS`), body `UpdateUserStatusRequest`.
- Account statuses: `PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `DEACTIVATED`.
- Rule: status changes bump token version so old sessions stop working.
- Source: `AdminController`, `AdminIdentityServiceImpl`.

### M01-F12 Super-admin session invalidation — IMPLEMENTED
- Endpoint: `POST /admin/super-admin/sessions/invalidate`. Invalidates active super-admin sessions.
- Source: `AdminController`.

### M01-F13 Admin customer listing — IMPLEMENTED
- Endpoint: `GET /admin/customers?query=&status=&page=0&size=20` (`IDENTITY_ADMIN`).
- Response: page object with `CustomerSummary` items.
- Source: `AdminCustomerController`.

### M01-F14 Admin outbox monitoring and replay — IMPLEMENTED
- Endpoints: `GET /admin/outbox-events/failed` (`IDENTITY_OUTBOX_READ`, Spring `Page` shape), `GET /admin/outbox-events/{eventId}` (`IDENTITY_OUTBOX_READ`), `POST /admin/outbox-events/{eventId}/replay` (`IDENTITY_OUTBOX_REPLAY`, 200).
- Source: `AdminOutboxController`, identity outbox repository.

## C. Frontend requirements
- Screens: Register, OTP verify, Login, Forgot password / Reset password, Profile, Admin customers list, Admin staff & permissions, Admin outbox monitor.
- Forms: registration (name, email, phone, password with strength hints 12+ upper/lower/digit/symbol), login, OTP 6-digit input with resend countdown 60 s, reset form, profile edit.
- Tables: admin customer list with query/status filters; outbox failed events with detail and replay action.
- Status indicators: account status chip; lockout message with wait time; role/permission chips.
- Messages: show `message` from error responses. Use `code` for branching (`AUTH_ACCOUNT_LOCKED`, `VALIDATION_FAILED`, `401`, `429`).
- Role visibility: admin menus visible only for `ADMIN` with matching permission codes; buyer-only screens hidden for admin-only accounts.

---

# M02 Catalog and Search

## A. Module overview

- **Purpose:** Product catalogue, categories/brands, search and facets, variants/media/attributes, recommendations, wishlist, admin product maintenance.
- **Supported roles:** Public reads; `BUYER` for wishlist; `ADMIN` with `CATALOG_WRITE`, `CATALOG_PUBLISH` or `SEARCH_ADMIN` for admin product endpoints.
- **Main entities/tables:** catalog products, product variants, product media, product attributes and attribute values, recommendation rules, wishlist items (Flyway migrations of catalog service).
- **Dependencies:** Inventory for stock/purchasability (frontend combines with `/inventory/availability`); media binary files come from operations media service; product price is stored in catalog and mirrored to pricing/inventory via internal flows.

## B. Feature inventory (15 features)

### M02-F01 Product list and detail — IMPLEMENTED
- Endpoints: `GET /products?query=&category=&brand=&productType=&sort=featured|newest|priceAsc|priceDesc&page=0&size=12` (public), `GET /products/{id}` (public, only `ACTIVE` products; otherwise `404 PRODUCT_NOT_FOUND`).
- Response: `PageResponse<ProductResponse>` / `ProductResponse { id, sku, name, brand, category, description, productType, price, currency, imageUrl, specs, status, featured, createdAt, updatedAt }`.
- Source: `CatalogController`, `CatalogServiceImpl`, `CatalogRepository`.

### M02-F02 Categories and brands facets — IMPLEMENTED
- Endpoints: `GET /categories`, `GET /brands` (public). Response `FacetResponse[] { name, productCount }`.
- Source: `CatalogController`.

### M02-F03 Product search — IMPLEMENTED
- Endpoints: `GET /search/products` and `POST /search/products` (public).
- Parameters/body: `SearchRequest` with `query, category, brand, model, productType, priceMin, priceMax, discountMin, discountMax, featured, variantSku, attributes{key:value}, sort, page, size`.
- Response: `PageResponse<SearchProductResponse>` with facets.
- Source: `CatalogExtController`, `CatalogExtServiceImpl`.

### M02-F04 Public product variants, media and attributes — IMPLEMENTED
- Endpoints: `GET /products/{id}/variants`, `GET /products/{id}/media`, `GET /products/{id}/attributes` (public).
- Response: `VariantResponse[]`, `ProductMediaResponse[]`, `{ attributeName: value }`.
- Source: `CatalogExtController`, `CatalogExtServiceImpl`.

### M02-F05 Product recommendations — IMPLEMENTED
- Endpoints: `GET /recommendations/homepage?limit=8`, `GET /recommendations/products/{id}?limit=8`, `GET /recommendations/cart?productIds=...&limit=8`.
- Rule: `/recommendations/**` requires a valid token at the gateway (not in the public GET list).
- Source: `CatalogExtController`, recommendation rules.

### M02-F06 Wishlist — IMPLEMENTED
- Role: `BUYER` only (class-level `hasRole('BUYER')`).
- Endpoints: `GET /wishlist`, `POST /wishlist/items { productId }` (201), `DELETE /wishlist/items/{productId}` (204).
- Response: `WishlistItemResponse[]` with product summary + `savedAt`.
- Source: `WishlistController`, `WishlistServiceImpl`.

### M02-F07 Admin product list, stats, create and update — IMPLEMENTED
- Endpoints: `GET /admin/products` (filters `query, category, brand, productType, status, sort, page, size`), `GET /admin/products/stats`, `POST /admin/products` (201), `PUT /admin/products/{id}`.
- Permission: any of `CATALOG_WRITE`, `CATALOG_PUBLISH`, `SEARCH_ADMIN`.
- Request: `ProductRequest`. Rules: valid `productType`, price >= 0 (`INVALID_PRODUCT_TYPE`, `INVALID_PRICE`); missing product returns `404 PRODUCT_NOT_FOUND`.
- Source: `AdminProductController`, `CatalogServiceImpl`.

### M02-F08 Admin attributes and product attribute values — IMPLEMENTED
- Endpoints: `GET /admin/attributes`, `POST /admin/attributes` (`AttributeRequest`), `GET /admin/products/{id}/attributes`, `PUT /admin/products/{id}/attributes` (object map of attribute -> value).
- Source: `CatalogExtController`, `CatalogExtServiceImpl`.

### M02-F09 Admin variants — IMPLEMENTED
- Endpoints: `GET /admin/products/{id}/variants`, `POST /admin/products/{id}/variants` (`VariantRequest`, 201), `PUT /admin/products/variants/{variantId}` (`VariantRequest`).
- Source: `CatalogExtController`, `CatalogExtServiceImpl`.

### M02-F10 Admin product media records — IMPLEMENTED
- Endpoints: `GET /admin/products/{id}/media`, `POST /admin/products/{id}/media` (`ProductMediaRequest`, 201), `PATCH /admin/products/{id}/media/{mediaId}/primary`, `DELETE /admin/products/{id}/media/{mediaId}` (204).
- Rule: these endpoints store media records (URL/reference). Binary upload goes through `POST /admin/media` in M07.
- Source: `CatalogExtController`, `CatalogExtServiceImpl`.

### M02-F11 Admin recommendation rules — IMPLEMENTED
- Endpoints: `GET /admin/recommendation-rules`, `POST /admin/recommendation-rules` (`RecommendationRuleRequest`), `PATCH /admin/recommendation-rules/{id}/active`.
- Source: `CatalogExtController`, `CatalogExtServiceImpl`.

### M02-F12 Admin category management — NOT IMPLEMENTED
- No admin create/update/delete category endpoints exist in source. Categories are read-only facets.

### M02-F13 Admin brand management — NOT IMPLEMENTED
- No admin create/update/delete brand endpoints exist in source.

### M02-F14 Product delete/archive/publish action — NOT IMPLEMENTED
- Only `PUT /admin/products/{id}` updates a product (including `status` if accepted by DTO). No dedicated delete, archive or publish endpoint exists.

### M02-F15 Reviews, ratings and admin search index operations — NOT IMPLEMENTED
- No review/rating controller exists. Gateway route `/api/v1/admin/search/**` exists but no controller handles it.

## C. Frontend requirements
- Screens: Product listing/search page, Product detail page, Wishlist, Admin products list/editor, Admin attributes, Admin variants/media editor, Admin recommendation rules.
- Components: filter sidebar (category, brand, condition type, price/discount range, attributes), sort select, pagination, product cards with stock badge from `/inventory/availability`, image gallery, variant selector, recommended products rail.
- Forms: product form (sku, name, brand, category, description, productType, price, currency, imageUrl, specs, status, featured), attribute form, variant form, media record form, rule form.
- Validation messages: required fields, non-negative price, valid productType, section hide on 404 for recommendations.
- Role visibility: admin controls hidden unless user has catalog permission; wishlist hidden for non-BUYER users.
- Important: stock is not part of `ProductResponse`. Always merge availability data and disable add-to-cart when `purchasable` is false.

---

# M03 Inventory and Refurbishment

## A. Module overview

- **Purpose:** Track physical/serialized devices and quantity stock, manage warehouses and store stock locations, refurbishment lifecycle, quality approval, reservations for checkout and public availability.
- **Supported roles:** Public availability reads; `ADMIN` with any of `INVENTORY_ADJUST`, `INVENTORY_TRANSFER`, `REFURB_INTAKE`, `REFURB_TECH`, `QUALITY_APPROVE` for admin endpoints; internal services use `X-Internal-Token`.
- **Main entities/tables:** inventory devices, warehouses, store-warehouse mapping, stock items/product configs, stock movements, reservations, refurbishment/quality inspection records (from migrations).
- **Dependencies:** Catalog product IDs; operations acquisition intake; pricing/checkout reservation calls; order/payment commit/release calls.

## B. Feature inventory (13 features)

### M03-F01 Availability lookup — IMPLEMENTED
- Endpoints: `GET /inventory/availability/{catalogProductId}?storeId=`, `GET /inventory/availability?productIds=&storeId=` (public at gateway).
- Response: `AvailabilityResponse { catalogProductId, storeId, availableUnits, reservedUnits, totalTrackedUnits, serializedAvailableUnits, serializedReservedUnits, quantityOnHandUnits, quantityReservedUnits, quantityAvailableUnits, inventoryModel, purchasable }`.
- Source: `InventoryAvailabilityController`.

### M03-F02 Admin device list, detail and stats — IMPLEMENTED
- Endpoints: `GET /admin/inventory/devices` (filters `status, sourceType, conditionGrade, ...`), `GET /admin/inventory/devices/{id}`, `GET /admin/inventory/stats`.
- Validation: unknown filter values return `400 INVALID_STATUS_FILTER`, `INVALID_SOURCE_FILTER`, `INVALID_CONDITION_FILTER`. Device not found: `404 INVENTORY_DEVICE_NOT_FOUND`.
- Device statuses: `INTAKE_PENDING`, `REFURBISHMENT_REQUIRED`, `REFURB_IN_PROGRESS`, `QUALITY_APPROVAL`, `AVAILABLE`, `RESERVED`, `SOLD`, `SCRAPPED`. Source types: `SUPPLIER_STOCK`, `CUSTOMER_ACQUISITION`. Grades: `NEW`, `USED`, `GRADE_A`, `GRADE_B`, `GRADE_C`, `SCRAP`.
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F03 Supplier stock intake — IMPLEMENTED
- Endpoint: `POST /admin/inventory/supplier-stock`. Creates devices from supplier stock (request DTO validated in service).
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F04 Device inspection and quality checks — IMPLEMENTED
- Endpoints: `POST /admin/inventory/devices/{id}/inspection`, `POST /admin/inventory/devices/{id}/quality-checks`.
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F05 Refurbishment start and complete — IMPLEMENTED
- Endpoints: `POST /admin/inventory/devices/{id}/refurbishment/start`, `POST /admin/inventory/devices/{id}/refurbishment/complete`.
- Source: `AdminInventoryController`, `InventoryServiceImpl`, `RepairServiceImpl` for repair records.

### M03-F06 Device approval to AVAILABLE — IMPLEMENTED
- Endpoint: `POST /admin/inventory/devices/{id}/approve`. Moves device to sellable state after quality approval.
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F07 Device scrap — IMPLEMENTED
- Endpoint: `POST /admin/inventory/devices/{id}/scrap`. Changes status to `SCRAPPED`.
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F08 Device move between locations — IMPLEMENTED
- Endpoint: `POST /admin/inventory/devices/{id}/move`.
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F09 Warehouses and store mapping — IMPLEMENTED
- Endpoints: `GET /admin/inventory/warehouses`, `POST /admin/inventory/warehouses`, `POST /admin/inventory/warehouses/{id}/store-mapping`.
- Rules: location type `WAREHOUSE` or `STORE`; invalid type -> `400 INVALID_LOCATION_TYPE`; store reference on non-store location -> `400 STORE_REFERENCE_NOT_ALLOWED`; duplicate code -> `409 WAREHOUSE_CODE_EXISTS`; unknown warehouse -> `404 WAREHOUSE_NOT_FOUND`; mapping non-store -> `409 LOCATION_NOT_A_STORE`; double mapping -> `409 STORE_ALREADY_MAPPED`.
- Source: `AdminInventoryController`, `InventoryServiceImpl`.

### M03-F10 Quantity stock listing, low-stock and product configs — IMPLEMENTED
- Endpoints: `GET /admin/inventory/stock`, `GET /admin/inventory/stock/low-stock`, `GET /admin/inventory/stock/product-configs/{catalogProductId}`, `PUT /admin/inventory/stock/product-configs/{catalogProductId}`.
- Rules: inventory model validated (`INVALID_INVENTORY_MODEL`), low-stock threshold non-negative (`INVALID_LOW_STOCK_THRESHOLD`); missing config `404 INVENTORY_PRODUCT_CONFIG_NOT_FOUND`, stock item `404 STOCK_ITEM_NOT_FOUND`.
- Source: `AdminInventoryController`, `InventoryStockServiceImpl`.

### M03-F11 Stock receipts, adjustments, transfers and thresholds — IMPLEMENTED
- Endpoints: `POST /admin/inventory/stock/receipts`, `POST /admin/inventory/stock/adjustments`, `POST /admin/inventory/stock/transfers`, `PUT /admin/inventory/stock/thresholds`.
- Rules: insufficient stock -> `409 INSUFFICIENT_STOCK`; transfer errors -> `409 STOCK_TRANSFER_FAILED`.
- Source: `AdminInventoryController`, `InventoryStockServiceImpl`.

### M03-F12 Internal reservations, commit, release and stats — IMPLEMENTED (internal)
- Endpoints (require `X-Internal-Token`): `POST /internal/v1/inventory/reservations`, `GET /internal/v1/inventory/reservations/{reservationReference}`, `POST .../release`, `POST .../commit`, `GET /internal/v1/inventory/availability/{catalogProductId}`, `GET /internal/v1/inventory/stock`, `GET /internal/v1/inventory/stats`, `POST /internal/v1/inventory/supplier-stock`, `POST /internal/v1/inventory/acquired-devices`, `GET /internal/v1/inventory/acquired-devices/{sellingRequestId}`.
- Rules: reservation/expiry must not reverse a completed sale; mismatches return `409 RESERVATION_STOCK_MISMATCH`.
- Source: `InternalInventoryController`, `InventoryStockServiceImpl`.

### M03-F13 Refurbishment and quality tracking in catalog operations view — IMPLEMENTED
- Description: Device lifecycle stats and status counts are exposed in `GET /admin/inventory/stats` (statuses `INTAKE_PENDING`, `REFURBISHMENT_REQUIRED`, `REFURB_IN_PROGRESS`, `QUALITY_APPROVAL`, etc.).
- Source: `InventoryServiceImpl` stats method.

## C. Frontend requirements
- Screens: Admin inventory devices list/detail, Device intake/refurb form, Quality check form, Warehouses & mapping, Stock list & low-stock, Stock receipt/adjustment/transfer forms, GST/stock product config.
- Buyer-facing: stock badge and purchasable flag from availability endpoints on product pages and carts.
- Status chips: all device statuses with colors; show source type and condition grade.
- Actions per device: inspect, quality check, start/complete refurb, approve, scrap, move. Hide or disable actions that do not fit the current status; show backend error message on 409.
- Validation: required codes, non-negative thresholds/costs, valid filters (use only enum values above).
- Role visibility: based on any of the inventory permissions; the backend accepts any one of the five codes.

---

# M04 Pricing and Checkout

## A. Module overview

- **Purpose:** Buyer cart, price computation, tax, shipping, coupons/promotions, checkout preview and idempotent order creation saga.
- **Supported roles:** `BUYER` for cart, preview and checkout; `BUYER` or `ADMIN` for shipping quote; authenticated user for public GST configuration; `ADMIN` with `PRICING_WRITE` or `PROMO_WRITE` for admin pricing/promotions.
- **Main entities/tables:** carts, cart items, coupons, coupon redemptions, promotion rules/offers, tax configurations, GST registration, shipping zones, shipping rates, checkout idempotency, outbox events.
- **Dependencies:** Catalog prices/product info, inventory reservations, orders service (order creation), payment service (not directly for checkout), operations (store/pickup context).

## B. Feature inventory (14 features)

### M04-F01 Cart management — IMPLEMENTED
- Role: `BUYER`.
- Endpoints: `GET /carts`, `POST /carts/items { productId, quantity? }` (201), `PATCH /carts/items/{itemId} { quantity }`, `DELETE /carts/items/{itemId}`, `DELETE /carts`.
- Response: `CartResponse { cartId, items[], itemCount, subtotal, currency, updatedAt }`, item `{ id, productId, sku, name, brand, imageUrl, productType, unitPrice, currency, quantity, lineTotal }`.
- Note: `{itemId}` is the cart item ID, not the product ID.
- Source: `CartController`, `CartCheckoutServiceImpl`, `CartMapper`.

### M04-F02 Checkout preview — IMPLEMENTED
- Role: `BUYER`. Endpoint: `GET /checkout/preview?couponCode=&fulfillmentMode=DELIVERY|PICKUP&storeId=&state=&city=&pincode=`.
- Response: `CheckoutPreviewResponse { items, itemCount, subtotal, shippingFee, total, currency, discountAmount, couponDiscountAmount, taxAmount, cgstAmount, sgstAmount, igstAmount, couponCode, fulfillmentMode, shippingZoneName, etaMinDays, etaMaxDays }`.
- Rule: `DELIVERY` uses address/zone; `PICKUP` uses store ID.
- Source: `CartController`, `CartCheckoutServiceImpl`, `CartCheckoutRepository`.

### M04-F03 Checkout order creation with idempotency — IMPLEMENTED
- Role: `BUYER`. Endpoint: `POST /checkout/orders`, optional header `Idempotency-Key`.
- Request: `CheckoutRequest { shippingAddress { fullName, phone, line1, line2, city, state, pincode }, couponCode, fulfillmentMode, storeId, paymentMethod, pickupContactName, pickupContactPhone }`.
- Rules: `DELIVERY` needs full shipping address; `PICKUP` needs `storeId`; `paymentMethod` allowed `UPI, CARD, NETBANKING, WALLET, COD` (not used to create payment). Same idempotency key with a different body -> `409 IDEMPOTENCY_KEY_REUSED`; in-progress duplicate -> `409 ORDER_IN_PROGRESS`.
- Response: `201` order map.
- Source: `CartController`, `CartCheckoutServiceImpl`, `CartCheckoutRepository`, `CheckoutIdempotencyRepository`.

### M04-F04 Shipping quote — IMPLEMENTED
- Role: `BUYER` or `ADMIN`. Endpoint: `POST /pricing/shipping/quote { pincode, city, state, subtotal }`.
- Source: `PricingController`, `PricingServiceImpl`, `ShippingRateRepository`.

### M04-F05 GST configuration read — IMPLEMENTED
- Endpoint: `GET /pricing/gst-configuration`. Gateway does not allow anonymous access to this path; send a token.
- Source: `PricingController`.

### M04-F06 Admin tax configurations — IMPLEMENTED
- Endpoints: `GET /admin/pricing/tax-configurations`, `POST /admin/pricing/tax-configurations`, `PATCH /admin/pricing/tax-configurations/{id}/active`.
- Permission: `PRICING_WRITE` or `PROMO_WRITE`.
- Source: `PricingController`, `PricingServiceImpl`, `TaxConfigurationRepository`.

### M04-F07 Admin GST configuration — IMPLEMENTED
- Endpoints: `GET /admin/pricing/gst-configuration`, `PUT /admin/pricing/gst-configuration`.
- Source: `PricingController`, `GstRegistrationRepository`.

### M04-F08 Admin coupons — IMPLEMENTED
- Endpoints: `GET /admin/promotions/coupons`, `POST /admin/promotions/coupons`, `PATCH /admin/promotions/coupons/{id}/active`.
- Request: `CouponRequest`.
- Source: `PricingController`, `CouponRepository`.

### M04-F09 Admin promotion rules — IMPLEMENTED
- Endpoints: `GET /admin/promotions/rules`, `POST /admin/promotions/rules`, `PATCH /admin/promotions/rules/{id}/active`.
- Request: `PromotionRequest`.
- Source: `PricingController`, `PromotionRuleRepository`.

### M04-F10 Admin shipping zones — IMPLEMENTED
- Endpoints: `GET /admin/pricing/shipping-zones`, `POST /admin/pricing/shipping-zones`.
- Source: `PricingController`, `ShippingZoneRepository`.

### M04-F11 Admin shipping rates — IMPLEMENTED
- Endpoints: `GET /admin/pricing/shipping-rates`, `POST /admin/pricing/shipping-rates`.
- Source: `PricingController`, `ShippingRateRepository`.

### M04-F12 Internal pricing and promotion APIs — IMPLEMENTED (internal)
- Endpoints (require `X-Internal-Token`): `GET /internal/v1/pricing/gst-configuration`, `GET /internal/v1/pricing/tax-configurations`, `GET /internal/v1/promotions/offers`, `POST /internal/v1/promotions/offers/{id}/active`.
- Source: `InternalPricingController`, `InternalPromotionController`.

### M04-F13 Guest checkout — NOT IMPLEMENTED
- Checkout and cart endpoints require `ROLE_BUYER`; no guest token or guest cart path exists.

### M04-F14 Standalone coupon validation/apply endpoint — NOT IMPLEMENTED
- Coupons are only applied through `couponCode` in checkout preview and checkout order requests. No separate apply/remove endpoint exists.

## C. Frontend requirements
- Screens: Cart, Checkout address/delivery/pickup form, Order summary with totals, Admin pricing (tax, GST, shipping zones/rates), Admin promotions (coupons, rules).
- Cart actions: increment/decrement quantity (PATCH), remove item, clear cart, proceed to checkout.
- Checkout form fields: shippingAddress (fullName, phone, line1, line2, city, state, pincode) or store pickup selection; coupon code; payment method select (COD/UPI/CARD/NETBANKING/WALLET).
- Always display preview totals from backend; do not recompute tax or shipping.
- Send one `Idempotency-Key` per checkout attempt; reuse it on retry of the same attempt.
- Validation: address required for delivery, storeId required for pickup, quantity >= 1, coupon errors shown inline from backend message.
- Role visibility: cart/checkout hidden for non-BUYER; admin pricing tabs visible with pricing permission.

---

# M05 Orders and Fulfillment

## A. Module overview

- **Purpose:** Order records and status lifecycle, order items, partial/full cancellations, shipments, invoices, credit/debit notes and GST summary.
- **Supported roles:** `BUYER` for own orders, shipments, cancellation and invoice; `ADMIN` with any of `ORDER_READ`, `ORDER_CANCEL`, `RETURN_APPROVE` for admin endpoints; internal order APIs for services.
- **Main entities/tables:** orders, order items, order status history, order idempotency, shipments, shipment items, cancellations, cancellation items, invoices, invoice items, credit notes, debit notes, outbox events.
- **Dependencies:** Pricing/checkout creates orders; payment confirms orders; inventory reserves/commits/releases stock; operations/courier tracking; support returns; notifications.

## B. Feature inventory (14 features)

### M05-F01 Buyer order list and detail — IMPLEMENTED
- Endpoints: `GET /orders?status=&query=&page=0&size=10`, `GET /orders/{id}` (BUYER, own orders only).
- Response: `PageResponse<OrderSummary { id, orderNumber, userId, status, total, currency, itemCount, createdAt, updatedAt, paymentStatus, refundStatus }>`, `OrderResponse` with items, timeline, address, totals, tax split, coupon, fulfillment mode/store, paymentStatus, refundStatus.
- Source: `OrderController`, `OrderServiceImpl`, `OrderRepository`.

### M05-F02 Buyer order cancel — IMPLEMENTED
- Endpoint: `POST /orders/{id}/cancel` (BUYER).
- Rule: allowed only in `PENDING_PAYMENT` or `CONFIRMED`; otherwise `409 INVALID_ORDER_TRANSITION` (or order status error from repository). Sets `CANCELLED` and adds history.
- Source: `OrderRepository.cancelOwn`.

### M05-F03 Buyer partial cancellation (cancel items) — IMPLEMENTED
- Endpoint: `POST /orders/{orderId}/cancel-items` (BUYER), body `CancelItemsRequest`.
- Source: `FulfillmentController`, `FulfillmentRepository`.

### M05-F04 Buyer shipment view — IMPLEMENTED
- Endpoint: `GET /orders/{orderId}/shipments` (BUYER). Lists shipments and items.
- Source: `FulfillmentController`, `FulfillmentRepository`.

### M05-F05 Buyer invoice view — IMPLEMENTED
- Endpoint: `GET /orders/{orderId}/invoice` (BUYER).
- Source: `FulfillmentController`, `InvoiceServiceImpl`.

### M05-F06 Admin order list, detail and status update — IMPLEMENTED
- Endpoints: `GET /admin/orders`, `GET /admin/orders/{id}`, `POST /admin/orders/{id}/status` (`UpdateStatusRequest { status, note? }`).
- Transition matrix: `PENDING_PAYMENT -> CANCELLED`; `CONFIRMED -> PACKED | CANCELLED`; `PACKED -> SHIPPED`; `SHIPPED -> DELIVERED`; no transitions from `DELIVERED` or `CANCELLED`. Invalid -> `409 INVALID_ORDER_TRANSITION`.
- Source: `AdminOrderController`, `OrderServiceImpl`, `OrderRepository.adminUpdateStatus`.

### M05-F07 Admin shipments — IMPLEMENTED
- Endpoints: `GET /admin/orders/{orderId}/shipments`, `POST /admin/orders/{orderId}/shipments` (201), `POST /admin/orders/shipments/{shipmentId}/status`.
- Rule: shipment creation only for orders in `CONFIRMED` or `PACKED` (`409 INVALID_ORDER_TRANSITION`). Shipment types `DELIVERY`, `PICKUP`. Shipment statuses and transitions:
  - `PENDING -> READY_FOR_PICKUP | DISPATCHED | CANCELLED`
  - `READY_FOR_PICKUP -> PICKED_UP | CANCELLED`
  - `PICKED_UP -> DELIVERED`
  - `DISPATCHED -> IN_TRANSIT | DELIVERED`
  - `IN_TRANSIT -> DELIVERED`
  - Invalid -> `409 INVALID_SHIPMENT_TRANSITION`.
  When all shipments are delivered, the order moves to `DELIVERED` and a status history row is written.
- Source: `FulfillmentController`, `FulfillmentRepository`.

### M05-F08 Admin cancellations and refund — IMPLEMENTED
- Endpoints: `GET /admin/orders/{orderId}/cancellations`, `POST /admin/orders/{orderId}/cancel-items`, `POST /admin/orders/cancellations/{cancellationId}/refund`.
- Rule: cancellation before active shipment; refund status `REFUND_PENDING` then `REFUNDED` when payment refund completes; no shipment in `DISPATCHED/IN_TRANSIT/DELIVERED/PICKED_UP` for full cancel.
- Source: `FulfillmentController`, `FulfillmentRepository`.

### M05-F09 Admin invoices — IMPLEMENTED
- Endpoints: `GET /admin/invoices`, `GET /admin/invoices/{invoiceId}`, `GET /admin/orders/{orderId}/invoice`, `POST /admin/orders/{orderId}/invoice` (201), `POST /admin/invoices/{invoiceId}/cancel`.
- Source: `FulfillmentController`, `InvoiceServiceImpl`.

### M05-F10 Credit and debit notes — IMPLEMENTED
- Endpoints: `POST /admin/invoices/{invoiceId}/credit-notes`, `POST /admin/invoices/{invoiceId}/debit-notes` (201).
- Source: `FulfillmentController`, `InvoiceServiceImpl`.

### M05-F11 GST report summary — IMPLEMENTED
- Endpoint: `GET /admin/gst/reports/summary`.
- Source: `FulfillmentController`, `InternalGstReportController` (internal variant `/internal/v1/gst/reports/summary`).

### M05-F12 Internal order APIs — IMPLEMENTED (internal)
- Endpoints: `POST /internal/v1/orders`, `GET /internal/v1/orders/{id}`, `POST /internal/v1/orders/{id}/payment-confirmed`, `POST /internal/v1/orders/{id}/cancel`, `GET /internal/v1/orders/stats`.
- Validation: customer, items, shipping address required; totals must match items; tax split must match; discount cannot exceed subtotal; fulfillment mode `DELIVERY|PICKUP`.
- Source: `InternalOrderController`, `OrderRepository`.

### M05-F13 Fulfillment carrier webhook — NOT IMPLEMENTED
- Gateway route `/api/v1/webhooks/fulfillment/**` exists but no controller handles it. Courier tracking webhooks are handled in operations (`POST /webhooks/shipping/{providerCode}`).

### M05-F14 Buyer address book — NOT IMPLEMENTED
- Shipping address is sent with checkout; no saved-address CRUD endpoint exists in source.

## C. Frontend requirements
- Screens: Buyer orders list, Order detail (items, totals, timeline, shipments, invoice download), Admin orders list/detail, Admin cancellations, Admin invoices and notes, Admin GST summary.
- Components: order status timeline, payment/refund status badges, shipment progress with items, cancel order button with allowed-status guard, cancel-items selector, invoice viewer, credit/debit note form.
- Actions: buyer cancel order (only when status is `PENDING_PAYMENT` or `CONFIRMED`), download/view invoice, view shipments.
- Admin actions: update order status (offer only valid next states), create shipment, advance shipment status, cancel items, process refund, create invoice, cancel invoice, add credit/debit note.
- Messages: map `409 INVALID_ORDER_TRANSITION` / `INVALID_SHIPMENT_TRANSITION` to clear state messages; never offer invalid transitions in the UI.
- Role visibility: admin order/invoice screens need matching order permissions; buyer screens require BUYER.

---

# M06 Payments

## A. Module overview

- **Purpose:** Purchase payment creation (online via Razorpay or COD), server-side verification, Razorpay webhook handling, refunds, admin reconciliation/audit, and selling payout records.
- **Supported roles:** `BUYER` for own purchase payments/refunds and selling payments; `ADMIN` with any of `PAYMENT_READ`, `PAYMENT_REFUND`, `PAYMENT_RECONCILE`, `PAYOUT_EXECUTE`; Razorpay webhook (signature protected, public path at gateway); internal services.
- **Main entities/tables:** purchase payments, payment refunds, selling payments, payment webhook events, payment audit/outbox (from migrations).
- **Dependencies:** Orders (payable status), Razorpay gateway, notifications, operations/selling requests, returns/warranty refunds via internal refund API.

## B. Feature inventory (11 features)

### M06-F01 Create purchase payment — IMPLEMENTED
- Endpoint: `POST /payments` (BUYER), optional header `Idempotency-Key`. Body `{ orderId, method }`.
- Methods: `UPI`, `CARD`, `NETBANKING`, `WALLET`, `COD`. Any other method (for example `RAZORPAY`) -> `400 INVALID_PAYMENT_METHOD`.
- Rules: order must exist (`404 ORDER_NOT_FOUND`) and be in `PENDING_PAYMENT` (`409 ORDER_NOT_PAYABLE`); an active payment (`SUCCESS`, `PAID_PENDING_CONFIRMATION`, `PENDING_COD`, `PROCESSING`) blocks a new one (`409 ORDER_ALREADY_PAID`). Same idempotency key with different body -> `409 IDEMPOTENCY_KEY_REUSED`; failed prior attempt may be retried.
- Online: creates a Razorpay order and returns payment with `gatewayOrderId`, `razorpayKeyId`, status `PROCESSING` (or `FAILED` if gateway order creation fails).
- COD: status `PENDING_COD`, order moves to `CONFIRMED`; do not call verify.
- Source: `PaymentController`, `PaymentRepository`, `RazorpayClient`.

### M06-F02 Verify online payment — IMPLEMENTED (gateway execution NOT VERIFIED)
- Endpoint: `POST /payments/{id}/verify` (BUYER), body `{ razorpayOrderId, razorpayPaymentId, razorpaySignature }`.
- Checks: payment must belong to buyer, must be online (`409 NOT_ONLINE_PAYMENT` for COD); order/payment id/signature/amount/currency/captured status checks by server and Razorpay. Errors include `400 PAYMENT_ORDER_MISMATCH`, `PAYMENT_SIGNATURE_INVALID`, `PAYMENT_GATEWAY_ORDER_MISMATCH`, `PAYMENT_AMOUNT_MISMATCH`, `PAYMENT_CURRENCY_MISMATCH`; `409 PAYMENT_NOT_CAPTURED`, `PAYMENT_NOT_VERIFIABLE`, `PAYMENT_GATEWAY_MISMATCH`, `PAYMENT_FAILED`; already `SUCCESS` is idempotent; gateway errors `PAYMENT_GATEWAY_ERROR`/`PAYMENT_GATEWAY_UNAVAILABLE`.
- On success: payment `SUCCESS`, order confirmation notification/event. In some paths payment is first set to `PAID_PENDING_CONFIRMATION` then completed.
- Call to the live Razorpay API was not executed (NOT VERIFIED for external gateway behavior).
- Source: `PaymentController`, `PaymentRepository`.

### M06-F03 Razorpay webhook processing — IMPLEMENTED
- Endpoint: `POST /webhooks/payments/razorpay` (public path; needs valid `X-Razorpay-Signature` and event ID).
- Rules: invalid signature -> `401 WEBHOOK_SIGNATURE_INVALID`; missing event id -> `400 WEBHOOK_EVENT_ID_MISSING`; missing type -> `400 WEBHOOK_EVENT_INVALID`; duplicate non-failed event returns `{"status":"DUPLICATE","eventId":...}`; processed returns `PROCESSED` with outcome. Failed event rows can be retried.
- Source: `PaymentWebhookController`, `PaymentRepository`.

### M06-F04 Buyer payment list and detail — IMPLEMENTED
- Endpoints: `GET /payments?status=&page=&size=`, `GET /payments/{id}` (BUYER, own).
- Response: `PageResponse<PurchasePaymentResponse>` with key fields `id, orderId, amount, currency, status, method, gatewayOrderId, razorpayKeyId, failureReason`.
- Source: `PaymentController`, `PaymentServiceImpl`.

### M06-F05 Buyer refund list for a payment — IMPLEMENTED
- Endpoint: `GET /payments/{id}/refunds` (BUYER, own). Response `RefundResponse[]`.
- Source: `PaymentController`.

### M06-F06 Admin payment management — IMPLEMENTED
- Endpoints: `GET /admin/payments?type=PURCHASE|SELLING&status=&query=&page=&size=`, `POST /admin/payments/{paymentId}/refunds` (supports `Idempotency-Key`), `GET /admin/payments/refunds?status=&paymentId=&page=&size=`, `PATCH /admin/payments/refunds/{refundId}/status`.
- Refund rules: amount > 0; refund statuses `PROCESSING`, `COMPLETED`, `FAILED`; payment status becomes `PARTIALLY_REFUNDED` or `REFUNDED` as supported by service.
- Errors: `400 INVALID_PAYMENT_TYPE`, `INVALID_PAYMENT_OUTCOME`; `404 PAYMENT_NOT_FOUND`, `REFUND_NOT_FOUND`.
- Source: `AdminPaymentController`, `PaymentServiceImpl`, `PaymentRepository`.

### M06-F07 Admin payment audit and reconciliation — IMPLEMENTED
- Endpoints: `GET /admin/payments/audit`, `GET /admin/payments/reconciliation`.
- Includes paid/refunded/COD totals and counts from payment repository.
- Source: `AdminPaymentController`.

### M06-F08 Selling payment listing (buyer) — IMPLEMENTED
- Endpoint: `GET /selling-payments?requestId=&status=&page=&size=` (BUYER, own). Response `PageResponse<SellingPaymentResponse>`.
- Source: `PaymentController`.

### M06-F09 Internal selling payments and refunds — IMPLEMENTED (internal)
- Endpoints: `POST /internal/v1/selling-payments` (outcome `COMPLETED` or `FAILED`; method validated), `GET /internal/v1/selling-payments`, `POST /internal/v1/payments/refunds`, `GET /internal/v1/payments/order-status`, `GET /internal/v1/payments/stats`.
- Source: `InternalPaymentController`, `InternalRefundController`, `PaymentRepository`.

### M06-F10 Alternative payment gateways — NOT IMPLEMENTED
- Only Razorpay is integrated for online payments. No Paytm/Stripe/PayU integration exists.

### M06-F11 Supporting payment methods (netbanking/wallet/UPI/card via Razorpay) — NOT VERIFIED
- The API accepts these method values and maps them to Razorpay methods, but live gateway behavior per method was not executed in this inspection.

## C. Frontend requirements
- Screens: Checkout payment step, Order payment status, Buyer payments/refunds list, Admin payments list, Admin refunds list/create, Admin reconciliation/audit view.
- Payment component: create payment after order creation, launch Razorpay checkout with returned `gatewayOrderId`/`razorpayKeyId`/amount, then call `/payments/{id}/verify`; for COD show "Pay on delivery" and never call verify.
- Never mark an order paid on the UI; reload order/payment after verify or webhook outcome.
- Retry handling: on gateway unavailable show Retry; keep order ID and idempotency key. Verify is safe to repeat.
- Messages: map specific codes (`PAYMENT_AMOUNT_MISMATCH`, `PAYMENT_NOT_CAPTURED`, etc.) to user-safe messages; log `correlationId`.
- Admin refund form: amount, reason, optional idempotency key; status update buttons with allowed refund status values.
- Role visibility: buyer payment data only for owner; admin payments/refunds require payment permissions.

---

# M07 Operations and Marketplace Administration

## A. Module overview

- **Purpose:** Stores and slots, repair booking, selling-request device acquisition, appointments, homepage content, media library, inspection checklists, courier providers/tracking, suppliers and purchase orders, procurement payments and reports.
- **Supported roles:** Public for stores/slots and public media content; `BUYER` for repairs and selling requests; `ADMIN` with store/operations permissions for most admin endpoints; `/admin/marketplace/**` needs only `ROLE_ADMIN`; public homepage endpoints require a token at the gateway (not anonymous).
- **Main entities/tables:** stores, store slots/appointments, repair bookings, selling requests + history + attachments + inspections + corrections, marketplace records, media assets, homepage sections/items/banners/campaigns, inspection checklists/items, courier providers/regions/tracking events, suppliers, purchase orders/receipts/items, supplier payments, outbox events.
- **Dependencies:** Inventory intake from completed selling requests; payment service selling payouts; catalog for product links; notification dispatch; rating/reporting stats.

## B. Feature inventory (23 features)

### M07-F01 Public store list, detail and slots — IMPLEMENTED
- Endpoints: `GET /stores?city=`, `GET /stores/{id}`, `GET /stores/{id}/slots?date=YYYY-MM-DD` (public at gateway).
- Response: `StoreResponse { id, code, name, addressLine1, addressLine2, city, state, pincode, phone, email, workingDays, openTime, closeTime, slotDurationMinutes, maxBookingsPerSlot, latitude, longitude, active }`; `SlotResponse[]`.
- Source: `StoreController`, `StoreRepository`.

### M07-F02 Repair booking and estimate decision — IMPLEMENTED
- Role: `BUYER` (class-level).
- Endpoints: `POST /repairs` (201), `GET /repairs/mine`, `POST /repairs/{id}/estimate { approved }`.
- Request: `RepairBookingRequest { device, issue, storeId, date, slot, notes }`. Response: `RepairBookingResponse { id, device, issue, estimate, status, date, slot }`.
- Issue options and estimates: `Screen / Display` 1499, `Battery / Charging` 899, `Audio / Connectivity` 599, `Software / Performance` 499, `Other / Diagnosis` 299.
- Statuses: `REQUESTED`, `CONFIRMED`, `UNDER_DIAGNOSIS`, `AWAITING_CUSTOMER_APPROVAL`, `REPAIR_IN_PROGRESS`, `QUALITY_CHECK`, `COMPLETED`, `CANCELLED`. Buyer can approve/reject estimate only when status is `AWAITING_CUSTOMER_APPROVAL`.
- Source: `RepairController`, `RepairServiceImpl`.

### M07-F03 Selling request (Sell Gadget) buyer flow — IMPLEMENTED
- Role: `BUYER`.
- Endpoints: `POST /selling-requests` (201), `GET /selling-requests?status=&query=&page=0&size=10`, `GET /selling-requests/{id}`, `POST /selling-requests/{id}/cancel { reason? }`, plus attachments `POST /selling-requests/{id}/attachments` (multipart `file`, query `attachmentType`), `GET /selling-requests/{id}/attachments/{attachmentId}/download`, `DELETE /selling-requests/{id}/attachments/{attachmentId}` (204).
- Create validation: device details required, visit type valid, preferred visit time required and not in the past, purchase year valid, email valid (`VALIDATION_FAILED`, `INVALID_VISIT_TYPE`, `VISIT_TIME_IN_PAST`, `INVALID_PURCHASE_YEAR`, `INVALID_EMAIL`).
- Attachment rules: buyer upload only in active statuses; invalid type -> `400 INVALID_ATTACHMENT_TYPE`; not allowed status -> `409 ATTACHMENT_NOT_ALLOWED`.
- Buyer cancel allowed in `SUBMITTED`, `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `VISIT_SCHEDULED`, `INSPECTION_IN_PROGRESS`, `INSPECTION_COMPLETED`; otherwise `409 INVALID_STATUS_TRANSITION`.
- Source: `SellingRequestController`, `SellingRequestRepository`, `AcquisitionStatus`.

### M07-F04 Admin store management — IMPLEMENTED
- Endpoints: `GET /admin/stores`, `GET /admin/stores/{id}`, `POST /admin/stores`, `PUT /admin/stores/{id}`.
- Permission: any of `STORE_MANAGE`, `WORKFORCE_MANAGE`, `WORKFORCE_SCHEDULE`, `REPAIR_ASSIGN`, `REPAIR_DIAGNOSE`, `REPAIR_QC`.
- Source: `AdminStoreController`.

### M07-F05 Admin selling request workflow — IMPLEMENTED
- Endpoints: `GET /admin/selling-requests` (`status, visitType, query, page, size`), `GET /admin/selling-requests/{id}`, `POST .../{id}/status` (`StatusUpdateRequest`), `.../notes` (`NotesRequest`), `.../messages` (`MessageRequest`; visibility validated), `.../schedule` (`ScheduleRequest`), `.../inspection/start`, `.../inspection/complete` (`CompleteInspectionRequest`), `.../collect` (`CollectRequest`), `.../payment/initiate`, `.../payment/record` (`RecordPaymentRequest` outcome/method/reference/failureReason), `.../inventory-intake`, `.../corrections` (GET/POST), attachments upload/download/delete, `.../inspections` (GET/POST), and `GET /admin/selling-requests/reports/acquisition?from=&to=&status=&format=pdf|xlsx`.
- Status rules: generic status endpoint accepts only `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `CUSTOMER_UNAVAILABLE`, `REJECTED`, `CUSTOMER_CANCELLED`, `INSPECTION_FAILED`, `COMPLETED`. Other statuses need their dedicated action (`400 DEDICATED_ACTION_REQUIRED`). Transitions follow `AcquisitionStatus` map (for example `SUBMITTED -> UNDER_REVIEW | CONTACT_PENDING | REJECTED | CUSTOMER_CANCELLED`; `INSPECTION_IN_PROGRESS -> INSPECTION_COMPLETED | INSPECTION_FAILED | CUSTOMER_CANCELLED`; `INSPECTION_COMPLETED -> DEVICE_COLLECTED | REJECTED | CUSTOMER_CANCELLED`; `DEVICE_COLLECTED -> PAYMENT_PENDING`; `PAYMENT_PENDING -> PAYMENT_COMPLETED | PAYMENT_FAILED`; `PAYMENT_COMPLETED -> COMPLETED`). Invalid -> `409 INVALID_STATUS_TRANSITION`.
- Inventory intake is allowed only from `COMPLETED`; repeated intake -> `409 INVENTORY_INTAKE_ALREADY_CREATED`.
- Source: `AdminSellingRequestController`, `SellingRequestRepository`, `InspectionChecklistController` (inspection endpoints).

### M07-F06 Online offer make/accept/decline — NOT IMPLEMENTED
- Statuses `OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED` exist in the enum and migration, but there are no buyer/admin API endpoints to create, view, accept or decline an offer. The generic admin status endpoint rejects those targets.

### M07-F07 Admin appointment management — IMPLEMENTED
- Endpoints: `GET /admin/appointments`, `GET /admin/appointments/{id}`, `PATCH /admin/appointments/{id}/reschedule`, `PATCH /admin/appointments/{id}/status`.
- Rules: store working hours and capacity enforced (`409 OUTSIDE_STORE_HOURS`, `SLOT_UNAVAILABLE`, `CUSTOMER_APPOINTMENT_CONFLICT`); validation `INVALID_VISIT_TYPE`; appointment not found `404 APPOINTMENT_NOT_FOUND`.
- Source: `AdminAppointmentController`, `AppointmentRepository`.

### M07-F08 Marketplace quick actions — PARTIALLY IMPLEMENTED
- Endpoints: `GET /admin/marketplace`, `POST /admin/marketplace/repairs/{id}`, `POST /admin/marketplace/stores/{id}`, `POST /admin/marketplace/offers/{id}`.
- Permission: `hasRole('ADMIN')` only; no fine-grained permission code.
- Partial because `/offers/{id}` operates on a domain with no buyer offer workflow, and the summary shape differs from a full marketplace module.

### M07-F09 Homepage content administration — IMPLEMENTED
- Endpoints: banners (`GET/POST /admin/homepage/banners`, `PUT .../{id}`, `PATCH .../{id}/active`), campaigns (same pattern), sections (`GET/POST /admin/homepage/sections`, `PUT .../{id}`, `PATCH .../{id}/active`), section items (`POST /admin/homepage/sections/{id}/items`, `DELETE .../{sectionId}/items/{itemId}`, `PATCH .../{sectionId}/items/{itemId}/active`).
- Source: `MediaContentController`.

### M07-F10 Public homepage content — PARTIALLY IMPLEMENTED
- Endpoints: `GET /homepage`, `GET /homepage/banners`, `GET /homepage/campaigns`.
- Partial because the gateway requires a token for `/homepage/**`; anonymous visitors cannot load homepage content. Frontend must send a token or treat it as authenticated content.

### M07-F11 Media library and public media content — IMPLEMENTED
- Admin: `POST /admin/media` (multipart `file`, optional query `title, altText, category, visibility` default `PUBLIC`), `GET /admin/media`, `GET /admin/media/{id}`, `PUT /admin/media/{id}`, `PATCH /admin/media/{id}/active`, `DELETE /admin/media/{id}`.
- Public: `GET /media/{id}/content` (binary inline; public path at gateway for `GET /media/*/content`).
- Source: `MediaContentController`, `MediaContentServiceImpl`.

### M07-F12 Inspection checklists — IMPLEMENTED
- Endpoints: `GET /admin/inspection-checklists`, `POST /admin/inspection-checklists` (`ChecklistRequest`), `GET /admin/inspection-checklists/{id}`, `PATCH /admin/inspection-checklists/{id}/active`, `GET /admin/inspection-checklists/active`.
- Source: `InspectionChecklistController`, `InspectionChecklistServiceImpl`.

### M07-F13 Courier provider and region administration — IMPLEMENTED
- Endpoints: `GET/POST /admin/shipping/couriers`, `GET/PUT /admin/shipping/couriers/{id}`, `PATCH .../{id}/active`, `GET/POST .../{id}/regions`, `GET /admin/shipping/courier-regions`, `PATCH /admin/shipping/courier-regions/{regionId}/active`.
- Rules: duplicate code `409 COURIER_CODE_EXISTS`; region base cost >= 0 and valid ETA (`400 VALIDATION_FAILED`); not found `404 COURIER_PROVIDER_NOT_FOUND`, `COURIER_REGION_NOT_FOUND`.
- Source: `CourierController`, `CourierRepository`.

### M07-F14 Courier selection — IMPLEMENTED
- Endpoint: `POST /admin/shipping/couriers/select`.
- Rules: inactive provider `409 COURIER_PROVIDER_INACTIVE`; no matching region/provider `409 NO_COURIER_AVAILABLE`.
- Source: `CourierController`, `CourierServiceImpl`, `CourierRepository`.

### M07-F15 Shipment tracking events (admin and webhook) — IMPLEMENTED
- Endpoints: `POST /admin/shipping/tracking`, `GET /admin/shipping/tracking`, `POST /webhooks/shipping/{providerCode}` (public path but requires `X-Webhook-Token` matching configured token; invalid -> `401 WEBHOOK_UNAUTHORIZED`).
- Rules: status must be a supported tracking status (`400 INVALID_TRACKING_STATUS`), source must be supported (`400 INVALID_TRACKING_SOURCE`).
- Source: `CourierController`, `CourierRepository`.

### M07-F16 Automated courier provider integration — NOT IMPLEMENTED
- No provider API calls are made for booking, label generation or live status polling. Tracking is manual admin entry or provider webhook push only; courier provider fields store API base URL/config ref only.

### M07-F17 Supplier management — IMPLEMENTED
- Endpoints: `GET /admin/suppliers`, `POST /admin/suppliers` (`SupplierRequest`, 201), `GET /admin/suppliers/{id}`, `PUT /admin/suppliers/{id}`, `PATCH /admin/suppliers/{id}/active`, `GET /admin/suppliers/{id}/history`.
- Rules: duplicate supplier code `409 SUPPLIER_CODE_EXISTS`; missing supplier `404 SUPPLIER_NOT_FOUND`; inactive supplier `409 SUPPLIER_INACTIVE`.
- Source: `SupplierProcurementController`, `SupplierProcurementRepository`.

### M07-F18 Purchase order approval and cancellation — IMPLEMENTED
- Endpoints: `GET /admin/purchase-orders`, `POST /admin/purchase-orders` (`PurchaseOrderRequest`, 201), `GET /admin/purchase-orders/{id}`, `POST .../{id}/approve`, `POST .../{id}/cancel`.
- Rules: approve only from `DRAFT`; cancel blocked when `RECEIVED`/`CANCELLED` or when receipts exist (`409 INVALID_PO_TRANSITION`, `PO_HAS_RECEIPTS`); validation errors `INVALID_DATE`, `VALIDATION_FAILED`; missing supplier/inactive supplier errors.
- Source: `SupplierProcurementController`, `SupplierProcurementRepository`.

### M07-F19 Purchase order receipts with idempotency — IMPLEMENTED
- Endpoints: `POST /admin/purchase-orders/{id}/receipts` (201; body `ReceiveRequest { idempotencyKey, notes, items }`), `GET /admin/purchase-orders/{id}/receipts`, `GET /admin/purchase-order-receipts/{receiptId}`.
- Rules: repeated idempotency key returns prior received result; same key with different content -> `409 IDEMPOTENCY_KEY_REUSED`; in-progress -> conflict; quantity over ordered -> `409 RECEIPT_QUANTITY_EXCEEDED`; PO moves to `PARTIALLY_RECEIVED`/`RECEIVED`.
- Source: `SupplierProcurementController`, `SupplierProcurementRepository`.

### M07-F20 Supplier payments and reconciliation — IMPLEMENTED
- Endpoints: `GET /admin/supplier-payments`, `POST /admin/supplier-payments` (`SupplierPaymentRequest`, 201), `POST /admin/supplier-payments/{id}/reconcile`.
- Allowed methods: `BANK_TRANSFER`, `UPI`, `CHEQUE`, `CASH`, `CARD`; invalid -> `400 INVALID_PAYMENT_METHOD`; supplier mismatch `400 SUPPLIER_MISMATCH`; failed payment cannot reconcile (`409 PAYMENT_FAILED`); not found `404 SUPPLIER_PAYMENT_NOT_FOUND`.
- Source: `SupplierProcurementController`, `SupplierProcurementRepository`.

### M07-F21 Procurement reports — IMPLEMENTED
- Endpoint: `GET /admin/procurement/reports`; internal `GET /internal/v1/procurement/stats`.
- Source: `SupplierProcurementController`.

### M07-F22 Workforce administration — NOT IMPLEMENTED
- Gateway route `/api/v1/admin/workforce/**` exists, but no controller handles it.

### M07-F23 Acquisition report export — IMPLEMENTED
- Endpoint: `GET /admin/selling-requests/reports/acquisition` returns PDF or XLSX file (`format=pdf|xlsx`), with rows filtered by `from`, `to`, `status`.
- Source: `SellingRequestRepository.reportRows`, `AdminSellingRequestController`.

## C. Frontend requirements
- Buyer screens: Store locator/stores, Repair booking + my repairs with estimate approve/reject, Sell Gadget multi-step form + request list/detail with attachments and timeline, public homepage sections/banners/campaigns, media content display.
- Admin screens: Stores, Selling requests list/detail with workflow action panel (status, schedule, inspection checklist, collect, payout initiate/record, inventory intake, corrections, messages, attachments, report export), Appointments, Marketplace quick view, Homepage editor, Media library, Inspection checklists, Courier providers/regions/tracking, Suppliers, Purchase orders + receipts, Supplier payments, Procurement report.
- Forms: use exact DTO fields listed in the API reference. For selling request create: deviceCategory, brand, model, variant, storage, purchaseYear, imeiSerial, conditionChecklist, accessories, customerNotes, visitType, preferredStoreId, preferredStart/End, address fields, customer contact fields.
- Status indicators: all 20 acquisition statuses, repair statuses, PO statuses (`DRAFT`, `APPROVED`, `PARTIALLY_RECEIVED`, `RECEIVED`, `CANCELLED`), supplier payment statuses (`RECORDED`, `RECONCILED`, `FAILED`), appointment statuses.
- UI actions must mirror state machine. Hide "make offer/accept" UI because no endpoints exist.
- Validation: date/time formats (`YYYY-MM-DD`, ISO instant), positive quantities, required address for home visit/pickup, pincode/state rules, file types for attachments.
- Role visibility: store ops permission for admin operation screens; marketplace quick actions visible to any ADMIN.

---

# M08 Support and Notifications

## A. Module overview

- **Purpose:** Support tickets, return policies and returns/refunds, warranty policies/entitlements/claims, notification preferences, template management, recipient setup, delivery logs and dispatch.
- **Supported roles:** `BUYER` for own tickets/returns/claims/entitlements; `BUYER` or `ADMIN` for notification preferences; `ADMIN` with `ROLE_ADMIN` and any of `SUPPORT_READ`, `SUPPORT_ESCALATE`, `RETURN_APPROVE` for admin support/returns/warranty/notification admin; internal notifications for other services.
- **Main entities/tables:** support tickets + messages, return policies, returns, return items, return inspections, return refunds, return saga/outbox, warranty policies, warranty entitlements, warranty claims, warranty appointments, warranty events, notification templates + versions + audit, notification preferences, admin recipients, notification deliveries/logs.
- **Dependencies:** Orders (return validation and order lookup), payments (return/warranty refunds via internal refund API), notifications, selling requests/repairs connections.

## B. Feature inventory (20 features)

### M08-F01 Buyer support tickets — IMPLEMENTED
- Endpoints: `POST /support/tickets` (`{ subject, category, description }`, 201), `GET /support/tickets?status=&page=0&size=10`, `GET /support/tickets/{id}`, `POST /support/tickets/{id}/messages { message }`.
- Rules: subject and description required; category must be one of `ORDER`, `PAYMENT`, `SELLING`, `ACCOUNT`, `PRODUCT`, `OTHER` (`400 INVALID_TICKET_CATEGORY`); message not allowed when ticket is `RESOLVED`/`CLOSED` (`409 TICKET_CLOSED`); buyer messages on `OPEN` ticket keep status `OPEN`.
- Source: `SupportController`, `SupportRepository`.

### M08-F02 Admin support ticket management — IMPLEMENTED
- Endpoints: `GET /admin/support/tickets`, `GET /admin/support/tickets/{id}`, `PATCH /admin/support/tickets/{id}/status { status, note? }`, `POST /admin/support/tickets/{id}/messages { message, internal? }`.
- Rules: statuses `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED` (`400 INVALID_TICKET_STATUS`); cannot move `OPEN` directly to `CLOSED` (`409 INVALID_TICKET_TRANSITION`); closed tickets reject messages (`409 TICKET_CLOSED`); staff non-internal message on `OPEN` ticket moves it to `IN_PROGRESS`.
- Source: `AdminSupportController`, `SupportRepository`.

### M08-F03 Return policies and effective policy — IMPLEMENTED
- Admin: `GET /admin/return-policies`, `POST /admin/return-policies` (`ReturnPolicyRequest`: categoryId, effectiveFrom, effectiveTo, returnWindowDays > 0, fullRefundAllowed, partialRefundAllowed, restockingFeePercent 0–100, policyText), `POST /admin/return-policies/{id}/active`.
- Buyer/user: `GET /return-policies/effective?categoryId=&date=`. Requires token at gateway; service is not public anonymous.
- Rules: validation `VALIDATION_FAILED`, `INVALID_DATE`; policy not found `404 RETURN_POLICY_NOT_FOUND`.
- Source: `ReturnsController`, `ReturnsRepository`.

### M08-F04 Buyer returns — IMPLEMENTED
- Endpoints: `POST /returns` (`CreateReturnRequest { orderId, returnMethod, pickupAddress, reason, items[{orderItemId, productId, categoryId, quantity}] }`, 201), `GET /returns?page=0&size=20`, `GET /returns/{id}`, `POST /returns/{id}/cancel`.
- Rules: order must be `DELIVERED` (`409 RETURN_NOT_ALLOWED`); methods `STORE_HANDOVER` or `HOME_PICKUP` (`400 INVALID_RETURN_METHOD`, pickup address required for pickup); items must belong to order, quantity >= 1 and <= ordered, not exceed previous returns (`400 INVALID_RETURN_QUANTITY`, `409 RETURN_QUANTITY_EXCEEDED`); effective return policy required (`409 RETURN_POLICY_NOT_FOUND`), window check (`409 RETURN_WINDOW_EXPIRED`), full/partial policy flags (`409 PARTIAL_RETURN_NOT_ALLOWED`, `FULL_RETURN_NOT_ALLOWED`).
- Buyer can cancel in `REQUESTED`, `PICKUP_SCHEDULED`, `INSPECTION_PENDING` (`409 RETURN_NOT_CANCELLABLE`).
- Source: `ReturnsController`, `ReturnsRepository`.

### M08-F05 Admin return processing — IMPLEMENTED
- Endpoints: `GET /admin/returns`, `GET /admin/returns/{id}`, `POST /admin/returns/{id}/pickup` (`SchedulePickupRequest`), `POST /admin/returns/{id}/received`, `POST /admin/returns/{id}/inspections` (outcome `PASSED|FAILED|NEEDS_FURTHER_REVIEW`), `POST /admin/returns/{id}/decision` (`{ decision: APPROVE|REJECT, note? }`).
- Rules: pickup only in `REQUESTED`/`PICKUP_SCHEDULED`; received only in `REQUESTED`/`PICKUP_SCHEDULED` -> `INSPECTION_PENDING`; inspect only in `INSPECTION_PENDING`/`NEEDS_FURTHER_REVIEW`; decision only after inspection (`APPROVE` requires `INSPECTION_PASSED`, otherwise `409 INSPECTION_REQUIRED`); invalid transitions `409 INVALID_RETURN_TRANSITION`; invalid decision `400 INVALID_RETURN_DECISION`.
- Statuses: `REQUESTED`, `PICKUP_SCHEDULED`, `INSPECTION_PENDING`, `INSPECTION_PASSED`, `INSPECTION_FAILED`, `NEEDS_FURTHER_REVIEW`, `APPROVED`, `REJECTED`, `REFUND_PROCESSING`, `REFUNDED`, `COMPLETED`, `CANCELLED`.
- Source: `ReturnsController`, `ReturnsRepository`.

### M08-F06 Admin return refund — IMPLEMENTED
- Endpoint: `POST /admin/returns/{id}/refund`.
- Rules: return must be `APPROVED` or `REFUND_PROCESSING` (`409 REFUND_NOT_READY`); refund already completed -> `409 REFUND_ALREADY_COMPLETED`; calls payment internal refund API; return/refund statuses `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`; if order has no successful payment `404 PAYMENT_NOT_FOUND` and return stays unchanged; on completion return becomes `COMPLETED`, refund `COMPLETED`.
- Source: `ReturnsController`, `ReturnsRepository`.

### M08-F07 Warranty policies and effective policy — IMPLEMENTED
- Admin: `GET /admin/warranty/policies`, `POST /admin/warranty/policies` (`PolicyRequest`), `POST /admin/warranty/policies/{id}/active`.
- User: `GET /warranty/policies/effective?categoryId=&date=` (token required at gateway).
- Source: `WarrantyController`, `WarrantyRepository`.

### M08-F08 Buyer warranty entitlements list — IMPLEMENTED
- Endpoint: `GET /warranty/entitlements` (BUYER). Response `EntitlementResponse[]`.
- Source: `WarrantyController`.

### M08-F09 Buyer warranty claim create/list/detail — IMPLEMENTED
- Endpoints: `POST /warranty/claims { entitlementId, issueDescription }` (201), `GET /warranty/claims?page=0&size=20`, `GET /warranty/claims/{id}`.
- Rules: entitlement must exist and belong to buyer (`404 ENTITLEMENT_NOT_FOUND`); issue description required; entitlement not expired (`409 WARRANTY_EXPIRED`); one open claim per entitlement (`409 OPEN_WARRANTY_CLAIM_EXISTS`).
- Source: `WarrantyController`, `WarrantyRepository`.

### M08-F10 Admin warranty claim scheduling, inspection and resolution — IMPLEMENTED
- Endpoints: `GET /admin/warranty/claims?status=&page=&size=`, `GET /admin/warranty/claims/{id}`, `POST .../{id}/appointments` (`AppointmentRequest { mode, scheduledAt, storeId?, pickupAddress?, notes? }`), `POST .../{id}/inspection` (`InspectionRequest` outcome `PASSED|FAILED|NEEDS_FURTHER_REVIEW`), `POST .../{id}/resolution` (`ResolutionRequest { resolution: REPAIR|REPLACEMENT|REFUND|REJECTION, notes, additionalChargeAmount, refundAmount }`).
- Rules: appointment modes `HOME_COURIER_PICKUP`, `STORE_HANDOVER`, `INSPECTION`; store required for `STORE_HANDOVER`, pickup address for home pickup/inspection; appointment allowed from `SUBMITTED`, `UNDER_REVIEW`, `INSPECTION_SCHEDULED`, `INSPECTED`; sets `INSPECTION_SCHEDULED`; inspection only in those statuses -> `INSPECTED`; resolution only from `INSPECTED` (`409 INSPECTION_REQUIRED`); resolution statuses: `REPAIR` -> `REPAIR_IN_PROGRESS`, `REPLACEMENT` -> `REPLACED`, `REFUND` -> `APPROVED`, `REJECTION` -> `REJECTED`.
- Statuses: `SUBMITTED`, `UNDER_REVIEW`, `INSPECTION_SCHEDULED`, `INSPECTED`, `APPROVED`, `REJECTED`, `REPAIR_IN_PROGRESS`, `REPLACED`, `REFUNDED`, `CLOSED`, `CANCELLED`.
- Source: `WarrantyController`, `WarrantyRepository`.

### M08-F11 Admin warranty charges, refunds, cost, close and report — IMPLEMENTED
- Endpoints: `POST .../{id}/additional-charge { status: PENDING|PAID|WAIVED }`, `POST .../{id}/refund`, `POST .../{id}/cost { costAmount >= 0, costNotes }`, `POST .../{id}/close`, `GET /admin/warranty/reports?from=&to=`.
- Rules: additional charge only when required and allowed; charge statuses `NOT_REQUIRED`, `PENDING`, `PAID`, `WAIVED`; refund only for resolution `REFUND` and status `APPROVED` (`409 REFUND_NOT_READY`, `409 REFUND_AMOUNT_REQUIRED`); close allowed from `REPAIR_IN_PROGRESS`, `REPLACED`, `REFUNDED`, `REJECTED`; otherwise `409 CLAIM_NOT_CLOSABLE`; refund success sets `REFUNDED`.
- Source: `WarrantyController`, `WarrantyRepository`.

### M08-F12 Warranty entitlement creation from order delivery — PARTIALLY IMPLEMENTED
- Internal endpoint `POST /internal/v1/warranty/entitlements` exists (`EntitlementRequest { orderId, orderItemId, userId, productId, categoryId, purchaseDate }`), and duplicate entitlement is rejected (`409 ENTITLEMENT_EXISTS`), but no admin or buyer API creates entitlements and the automatic call from order delivery was not found in the inspected call sites. Frontend cannot create entitlements.

### M08-F13 Notification preferences — IMPLEMENTED
- Endpoints: `GET /notifications/preferences`, `PUT /notifications/preferences { eventCategory, channel, enabled }` (BUYER or ADMIN).
- Response: `PreferenceResponse[]`.
- Source: `NotificationAdminController`.

### M08-F14 Buyer notification inbox/message list — NOT IMPLEMENTED
- No `GET /notifications` message list endpoint exists. Migration V4 dropped read columns. Only preferences are available. No unread count or mark-as-read API.

### M08-F15 Admin notification templates, versions and audit — IMPLEMENTED
- Endpoints: `GET /admin/notifications/templates`, `POST .../templates` (`TemplateRequest { templateKey, name, channel EMAIL|SMS|IN_APP, eventCategory, subjectTemplate, bodyTemplate, critical?, active?, changeNote? }`, 201), `GET .../templates/{id}`, `PUT .../templates/{id}`, `PATCH .../{id}/active`, `GET .../{id}/versions`, `GET .../{id}/audit`.
- Source: `NotificationAdminController`, `NotificationRepository`/template service.

### M08-F16 Admin notification recipients — IMPLEMENTED
- Endpoints: `GET /admin/notifications/recipients`, `PUT /admin/notifications/recipients { eventCategory, email, mobile }` (at least one of email/mobile required).
- Source: `NotificationAdminController`.

### M08-F17 Admin delivery logs and retry — IMPLEMENTED
- Endpoints: `GET /admin/notification-delivery-logs`, `GET /admin/notification-delivery-logs/{id}`, `POST /admin/notification-delivery-logs/{id}/retry`.
- Source: `NotificationAdminController`.

### M08-F18 Internal notification dispatch and stats — IMPLEMENTED (internal)
- Endpoints: `POST /internal/v1/notifications` (DispatchRequest supports dedupeKey, channels, principal, admin recipient, variables), `GET /internal/v1/support/stats`, `GET /internal/v1/notifications/stats`, `GET /internal/v1/warranty/reports`.
- Source: `InternalSupportController`.

### M08-F19 Outbound email/SMS provider delivery — NOT VERIFIED
- Template, preference and delivery-log logic exists in source, but actual external email/SMS sending provider and credentials were not inspected or tested. In-app delivery logs are recorded by dispatch code.

### M08-F20 Push notifications / real-time alerts — NOT IMPLEMENTED
- No WebSocket, SSE or push notification endpoint exists in source. Channels are EMAIL, SMS and IN_APP (template enum), but no real-time delivery API is exposed.

## C. Frontend requirements
- Buyer screens: Support tickets list/create/detail with message thread, Returns list/create/detail with cancel, Warranty entitlements + claim submission/list/detail, Notification preferences.
- Admin screens: Support tickets, Return policies, Returns queue/detail with pickup/receive/inspection/decision/refund actions, Warranty policies, Claims queue/detail with appointment/inspection/resolution/charge/refund/cost/close actions, Warranty report, Notification templates editor/versions/audit, Recipients, Delivery logs with retry.
- Status indicators: ticket (`OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`), return lifecycle, refund status, warranty claim lifecycle, charge status.
- Forms: `CreateTicketRequest`, `CreateReturnRequest`, `ReturnPolicyRequest`, `AppointmentRequest`, `InspectionRequest`, `ResolutionRequest`, `TemplateRequest`, `CostRequest`.
- Validation: category enum, return method/pickup address, dates ISO, non-negative amounts, store for store handover, pickup address for home pickup/inspection, at least one recipient contact.
- Messages: show backend `message`; map `409` state conflicts to disabled buttons and guidance.
- Role visibility: buyer-only actions based on ownership; admin actions require support permission (`SUPPORT_READ`/`SUPPORT_ESCALATE`/`RETURN_APPROVE`).
- Do not build a notification bell/inbox that expects message list; only preferences are available.

---

# M09 Reporting and Analytics

## A. Module overview

- **Purpose:** Admin dashboards, cross-service analytics summaries, business reports, snapshot history and PDF/XLSX export.
- **Supported roles:** `ADMIN` with any of `ANALYTICS_SALES_READ`, `ANALYTICS_INVENTORY_READ`, `ANALYTICS_REPAIR_READ`, `ANALYTICS_SUPPORT_READ`, `ANALYTICS_FINANCE_READ`, `REPORT_EXPORT`, `REPORT_READ`.
- **Main entities/tables:** report snapshots and report definitions (reporting service migrations); other data is read through internal service APIs and the reporting database.
- **Dependencies:** identity, catalog, inventory, pricing, orders, payments, operations, support internal stats endpoints.

## B. Feature inventory (5 features)

### M09-F01 Admin analytics overview and domain summaries — IMPLEMENTED
- Endpoints: `GET /admin/analytics/overview`, `/customers`, `/catalog`, `/inventory`, `/orders`, `/payments`, `/acquisitions`, `/support`, `/notifications`.
- Source: `AdminAnalyticsController`, `AnalyticsService` / `BusinessReportService` in reporting service.

### M09-F02 Business reports — IMPLEMENTED
- Endpoints: `GET /admin/reports/overview`, `GET /admin/reports/{reportType}` (`reportType` is validated by service).
- Source: `AdminBusinessReportController`, `BusinessReportService`.

### M09-F03 Report snapshot history — IMPLEMENTED
- Endpoint: `GET /admin/reports/snapshots/history`.
- Source: `AdminBusinessReportController`, report snapshot repository.

### M09-F04 Report export — IMPLEMENTED
- Endpoint: `GET /admin/reports/{reportType}/export?format=pdf|xlsx` returns binary with `Content-Disposition: attachment`.
- Source: `AdminBusinessReportController`, export implementation.

### M09-F05 Scheduled report generation and email delivery — NOT IMPLEMENTED
- No scheduler or delivery mechanism was found for automatic report runs/emails. Reports are generated on request only.

## C. Frontend requirements
- Screens: Admin dashboard (overview cards), Analytics sub-pages (customers, catalog, inventory, orders, payments, acquisitions, support, notifications), Reports page with report type selector, snapshot history, export buttons (PDF/XLSX).
- Components: KPI cards, tables, charts from returned summary maps/arrays, date range selectors where accepted, download handling for file responses.
- Validation/messages: show 403/empty state when reporting permissions are missing; handle file download errors separately from JSON errors.
- Role visibility: reporting menu requires any reporting permission code.

---

# M10 API Gateway and Shared Infrastructure

## A. Module overview

- **Purpose:** Single public entry point, routing by path prefix, JWT validation and claim-to-authority mapping, coarse role authorization, rate limiting, CORS, correlation IDs, Swagger aggregation, service discovery, internal API denial.
- **Supported roles:** Public routes as configured, `ADMIN` for `/api/v1/admin/**`, `ADMIN` or `BUYER` for buyer flows, authenticated for other paths.
- **Main components:** `revocart-gateway` (`application.yml`, `GatewaySecurityConfig`, JWT converter, rate limiters), `revocart-eureka`.

## B. Feature inventory (8 features)

### M10-F01 Path-prefix routing to services — IMPLEMENTED
- Routes in `application.yml` for identity, catalog, inventory, pricing, orders, payments, operations, support, reporting, plus Swagger docs routes.
- Placeholder prefixes without handlers: `/api/v1/admin/workforce/**`, `/api/v1/admin/search/**`, `/api/v1/webhooks/fulfillment/**`, `/api/v1/webhooks/notifications/**`, `/api/v1/pricing/products/**`.

### M10-F02 JWT validation and claim mapping — IMPLEMENTED
- Gateway is an OAuth2 resource server; maps token `roles` to `ROLE_ADMIN`/`ROLE_BUYER` and maps permission codes to authorities with the same name. Identity service issues tokens with roles and permissions.

### M10-F03 Public/anonymous access — PARTIALLY IMPLEMENTED
- Public GETs: `/categories/**`, `/brands/**`, `/products/**`, `/search/**`, `/pricing/products/**`, `/stores/**`, `/media/*/content`, `/inventory/availability/**`. Auth endpoints except logout are public; webhooks are public at the gateway.
- Partial because `/homepage/**`, `/recommendations/**`, `/return-policies/effective`, `/warranty/policies/effective`, `/pricing/gst-configuration` and `/media/**` listing paths are not public even though frontend may expect them for anonymous browsing.

### M10-F04 Rate limiting — IMPLEMENTED
- Default 120 req/min; login 10/min; OTP 5/min; checkout 20/min; payments 20/min. Returns 429 with `Retry-After`.

### M10-F05 CORS — IMPLEMENTED
- Configurable allowed origin patterns (local default `http://localhost:*`); methods GET/POST/PUT/PATCH/DELETE/OPTIONS; credentials allowed.

### M10-F06 Correlation ID and shared error shape — IMPLEMENTED
- Services return `{ timestamp, status, code, message, path, correlationId, fieldErrors[] }`; gateway writes similar errors for 401/403. Gateway removes `Cookie` header.

### M10-F07 Service discovery and Swagger aggregation — IMPLEMENTED
- Eureka for service registry (`lb://` URIs); gateway aggregates Swagger groups via `/v3/api-docs/{service}` and `GET /v3/api-docs/ordered-swagger-config`.

### M10-F08 Internal API protection — IMPLEMENTED
- Gateway denies `/api/v1/internal/**`. Internal service endpoints validate `X-Internal-Token` (default local value in config; not for frontend use).

## C. Frontend requirements
- Use one base URL (`http://localhost:8080/api/v1`), never direct service ports.
- Send `Authorization: Bearer <token>` on all non-public calls, including homepage, recommendations, effective policies and GST config.
- Handle 429 with `Retry-After`; handle 401 by one shared refresh attempt then sign out; handle 403 by hiding or disabling unauthorized admin actions.
- Never send `Cookie` headers or call internal/webhook paths.
- Log `correlationId` from errors for support.

---

# Role-wise functionality (confirmed by backend)

## Public (no login)
- Register, OTP request/verify, login, refresh, password reset request/confirm, JWKS.
- Product list/detail, categories, brands, search, product variants/media/attributes, inventory availability.
- Public stores, slots, media content binary.
- Razorpay webhook and shipping provider webhook (provider tokens/signatures; not for users).

## BUYER (role `BUYER`, account `ACTIVE`)
- Profile view/update, logout.
- Wishlist, cart, checkout preview/order, shipping quote, GST configuration read, orders and cancellations, shipments, invoice view.
- Purchase payments/verify/refunds, selling payment history.
- Stores/slots, repair booking and estimate approval, selling requests and attachments.
- Support tickets, returns and cancel, warranty entitlements/claims, notification preferences.
- Token permissions: buyer accounts have no admin permissions by design.

## ADMIN (role `ADMIN` + permission codes)
- Identity: staff users, user permissions, permission groups, user status/unlock, role permissions, permission catalogue, super-admin session invalidation, customer list, outbox.
- Catalog: products, attributes, variants, media records, recommendation rules (catalog permission).
- Inventory: devices, intake, inspection, quality, refurbishment, approve/scrap/move, warehouses, stock, reservations (internal).
- Pricing: tax, GST, coupons, rules, shipping zones/rates.
- Orders: orders, status, shipments, cancellations/refunds, invoices, credit/debit notes, GST summary.
- Payments: payments, refunds, audit, reconciliation, payout execution permission.
- Operations: stores, selling requests workflow, appointments, marketplace quick actions (ADMIN only), homepage, media, checklists, couriers, suppliers, purchase orders, supplier payments, procurement reports.
- Support: tickets, return policies/returns, warranty policies/claims, notification templates/recipients/logs. Admin can also read/update own notification preferences.
- Reporting: all analytics and reports with reporting permission.

## Seller / Marketplace Partner
- **Not a backend role.** No `SELLER`, `PARTNER` or seller application/listing/offer APIs exist. Seller-like functions (supplier records, procurement) are offline business records managed by ADMIN. Do not build seller login or seller dashboard.

## Technician / Operations Staff
- **Not a separate login role.** Staff users use `ADMIN` with store/operations permissions (`STORE_MANAGE`, `WORKFORCE_MANAGE`, `WORKFORCE_SCHEDULE`, `REPAIR_ASSIGN`, `REPAIR_DIAGNOSE`, `REPAIR_QC`) or inventory permissions (`REFURB_TECH`, `QUALITY_APPROVE`, etc.). There is no ownership check that limits a staff user to assigned repairs/stores in the controllers inspected.

## Support Staff
- **Not a separate login role.** Staff users use `ADMIN` with `SUPPORT_READ`, `SUPPORT_ESCALATE` or `RETURN_APPROVE`. No per-agent assignment field or agent-only endpoint exists.

---

# End-to-end business workflows

Each step shows the gateway path, responsible service and key state change. "Internal" calls are service-to-service and not for the frontend.

## W01 Registration and authentication
1. `POST /api/v1/auth/register` (identity) -> account `PENDING_VERIFICATION`, OTP challenge created.
2. `POST /api/v1/auth/otp/request` (identity) -> OTP generated (delivery not verified); optionally resend.
3. `POST /api/v1/auth/otp/verify` (identity) -> account `ACTIVE`, tokens returned.
4. `POST /api/v1/auth/login` (identity) -> lockout counters reset; tokens returned; failed attempts increment and at 5 lock for 15 min (`423`).
5. `POST /api/v1/auth/token/refresh` (identity) -> rotated token pair.
6. `POST /api/v1/auth/logout` (identity) -> refresh token revoked; optional all sessions.

## W02 Buyer profile and account
1. `GET /api/v1/users/me` (identity) -> profile, roles, permissions.
2. `PUT /api/v1/users/me` (identity) -> updated fullName/phone.
3. `POST /api/v1/auth/password-reset/request` -> OTP; `POST /api/v1/auth/password-reset/confirm` -> password changed, tokens version bumped.
4. Admin: `GET /api/v1/admin/customers`, `POST /api/v1/admin/users/{id}/status`, `POST /api/v1/admin/users/{id}/unlock`.
- Account states: `PENDING_VERIFICATION -> ACTIVE -> SUSPENDED / DEACTIVATED` (no self-service delete endpoint).

## W03 Product browsing and search
1. `GET /api/v1/products` or `GET /api/v1/search/products` (catalog) -> product list with facets.
2. `GET /api/v1/products/{id}`, `.../variants`, `.../media`, `.../attributes` (catalog).
3. `GET /api/v1/inventory/availability?productIds=...` (inventory) -> stock and `purchasable`.
4. `GET /api/v1/recommendations/homepage|products/{id}|cart` (catalog, token required).
5. Wishlist: `POST /api/v1/wishlist/items`, `GET /api/v1/wishlist`, `DELETE /api/v1/wishlist/items/{productId}` (catalog, BUYER).

## W04 Cart and checkout
1. `POST /api/v1/carts/items` (pricing) -> cart item added.
2. `PATCH /api/v1/carts/items/{itemId}` / `DELETE .../{itemId}` / `DELETE /api/v1/carts`.
3. Optional `POST /api/v1/pricing/shipping/quote` (pricing).
4. `GET /api/v1/checkout/preview?fulfillmentMode=&couponCode=&...` (pricing) -> totals, tax split, shipping, coupon discount.
5. `POST /api/v1/checkout/orders` with `Idempotency-Key` (pricing -> orders/inventory via internal calls) -> order created in `PENDING_PAYMENT`; inventory reservation created (internal reservation flow); pricing computes current prices and validates coupon.
- State: order `PENDING_PAYMENT`; payment not yet created; cart cleared as per service implementation.

## W05 Payment processing
1. `POST /api/v1/payments { orderId, method }` with optional `Idempotency-Key` (payment).
   - Online (`UPI`, `CARD`, `NETBANKING`, `WALLET`): payment `PROCESSING` (Razorpay order created). If gateway fails: `FAILED`.
   - `COD`: payment `PENDING_COD`; order moves to `CONFIRMED` (internal call).
2. Online callback: `POST /api/v1/payments/{id}/verify` (payment) -> verifies signature and Razorpay payment status; payment may pass `PROCESSING -> PAID_PENDING_CONFIRMATION -> SUCCESS`; order becomes `CONFIRMED` on payment confirmed (internal order endpoint).
3. Provider server callback: `POST /api/v1/webhooks/payments/razorpay` (payment) -> signature checked, event deduped, payment updated and order confirmed.
4. Failure/retry: failed online payment can be retried by creating a new payment (same order if still `PENDING_PAYMENT`).
- Payment states: `PROCESSING`, `PAID_PENDING_CONFIRMATION`, `SUCCESS`, `FAILED`, `PENDING_COD`, `PARTIALLY_REFUNDED`, `REFUNDED`.
- Refund states: `PROCESSING`, `COMPLETED`, `FAILED`.

## W06 Order management
1. `GET /api/v1/orders` / `GET /api/v1/orders/{id}` (orders) -> status, items, timeline, payment/refund status.
2. Buyer cancel: `POST /api/v1/orders/{id}/cancel` only in `PENDING_PAYMENT`/`CONFIRMED` -> `CANCELLED`; internal inventory release and refund handling as implemented.
3. Partial cancel: `POST /api/v1/orders/{orderId}/cancel-items` (buyer) or admin equivalent.
4. `GET /api/v1/orders/{orderId}/shipments`, `GET /api/v1/orders/{orderId}/invoice`.
- Order states: `PENDING_PAYMENT -> CONFIRMED -> PACKED -> SHIPPED -> DELIVERED`; `PENDING_PAYMENT/CONFIRMED -> CANCELLED` (admin transition matrix). Buyer cancel restricted to first two states.

## W07 Seller registration and store approval
- **Not supported.** No seller registration/application, KYC, store-onboarding or store-approval workflow exists. Stores are created/updated only by ADMIN via `/admin/stores`. Do not build seller onboarding.
- Related admin workflow: create store (`POST /admin/stores`), manage slots/appointments, inspections via selling requests.

## W08 Product and inventory management
1. Admin creates product `POST /api/v1/admin/products` -> catalog record.
2. Adds attributes `PUT /admin/products/{id}/attributes`, variants `POST .../variants`, media records `POST .../media` (binary upload `POST /admin/media`).
3. Inventory: `POST /admin/inventory/warehouses`, `POST /admin/inventory/supplier-stock` -> devices `INTAKE_PENDING`; or quantity stock receipt `POST /admin/inventory/stock/receipts`.
4. Availability becomes visible via `GET /inventory/availability/...`.
5. Stock listing/config: `/admin/inventory/stock`, `/stock/product-configs/{catalogProductId}`.

## W09 Refurbishment and quality inspection
1. Device exists from supplier stock or acquisition (`CUSTOMER_ACQUISITION` via internal acquired-devices call).
2. `POST /admin/inventory/devices/{id}/inspection` -> inspection result.
3. `POST /admin/inventory/devices/{id}/quality-checks`.
4. `POST /admin/inventory/devices/{id}/refurbishment/start` -> `REFURB_IN_PROGRESS`.
5. `POST /admin/inventory/devices/{id}/refurbishment/complete` -> ready for approval.
6. `POST /admin/inventory/devices/{id}/approve` -> `AVAILABLE`; or `.../scrap` -> `SCRAPPED`; `.../move` changes location.
- Device states: `INTAKE_PENDING`, `REFURBISHMENT_REQUIRED`, `REFURB_IN_PROGRESS`, `QUALITY_APPROVAL`, `AVAILABLE`, `RESERVED`, `SOLD`, `SCRAPPED`.
- Inspection checklists: config via `/admin/inspection-checklists`, applied in selling request inspections (`POST/GET /admin/selling-requests/{id}/inspections`).

## W10 Shipment and delivery management
1. Order `CONFIRMED` or `PACKED` -> admin `POST /api/v1/admin/orders/{orderId}/shipments` creates shipment `PENDING` (type `DELIVERY` or `PICKUP`).
2. `POST /api/v1/admin/orders/shipments/{shipmentId}/status` advances through allowed transitions:
   - `PENDING -> READY_FOR_PICKUP | DISPATCHED | CANCELLED`
   - `READY_FOR_PICKUP -> PICKED_UP | CANCELLED`
   - `PICKED_UP -> DELIVERED`
   - `DISPATCHED -> IN_TRANSIT | DELIVERED`
   - `IN_TRANSIT -> DELIVERED`
3. When all shipments are `DELIVERED`, order becomes `DELIVERED` (status history written) and buyer gets `ORDER_DELIVERED` notification attempt.
4. Ops additions: `POST /admin/shipping/couriers/select`, tracking events `POST /admin/shipping/tracking`, provider push `POST /webhooks/shipping/{providerCode}`. Tracking does not auto-advance shipment status.

## W11 Returns and refunds
1. Buyer `POST /api/v1/returns` for a `DELIVERED` order, method `STORE_HANDOVER` or `HOME_PICKUP`, items and quantities validated against order/policy/window. Return `REQUESTED`.
2. Admin: `POST /admin/returns/{id}/pickup` (if pickup) -> `PICKUP_SCHEDULED`; `POST .../received` -> `INSPECTION_PENDING`; `POST .../inspections` -> `INSPECTION_PASSED | INSPECTION_FAILED | NEEDS_FURTHER_REVIEW`.
3. Admin decision `POST /admin/returns/{id}/decision`:
   - APPROVE only from `INSPECTION_PASSED` -> `APPROVED`; a refund row is created with amount and status `PENDING`.
   - REJECT -> `REJECTED` (allowed from inspection outcomes; refund completed blocks rejection).
4. Admin `POST /admin/returns/{id}/refund` -> payment internal refund -> return `REFUND_PROCESSING` or `COMPLETED`; refund `PROCESSING -> COMPLETED` (on sync) or `FAILED` on gateway error. Once payment confirms completion, return becomes `COMPLETED`.
- Cancel: buyer can cancel `REQUESTED`, `PICKUP_SCHEDULED`, `INSPECTION_PENDING` -> `CANCELLED`.
- Return statuses: `REQUESTED`, `PICKUP_SCHEDULED`, `INSPECTION_PENDING`, `INSPECTION_PASSED`, `INSPECTION_FAILED`, `NEEDS_FURTHER_REVIEW`, `APPROVED`, `REJECTED`, `REFUND_PROCESSING`, `REFUNDED`, `COMPLETED`, `CANCELLED`.

## W12 Warranty management
1. Entitlement exists (created via internal API; auto-creation trigger from order delivery not verified/not in inspected call sites).
2. Buyer `GET /warranty/entitlements`, then `POST /warranty/claims { entitlementId, issueDescription }` -> `SUBMITTED`. Checks expiry and one open claim.
3. Admin `POST /admin/warranty/claims/{id}/appointments` -> `INSPECTION_SCHEDULED` (modes `HOME_COURIER_PICKUP`, `STORE_HANDOVER`, `INSPECTION`).
4. Admin `POST .../inspection` -> `INSPECTED` (outcome `PASSED|FAILED|NEEDS_FURTHER_REVIEW`).
5. Admin `POST .../resolution`:
   - `REPAIR` -> `REPAIR_IN_PROGRESS`
   - `REPLACEMENT` -> `REPLACED`
   - `REFUND` -> `APPROVED` (refund amount required to process)
   - `REJECTION` -> `REJECTED`
6. Additional charge `POST .../additional-charge` (`PENDING|PAID|WAIVED`), cost `POST .../cost`, refund `POST .../refund` (from `APPROVED` with resolution `REFUND` -> `REFUNDED`), close `POST .../close` from `REPAIR_IN_PROGRESS|REPLACED|REFUNDED|REJECTED` -> `CLOSED`.
- Claim statuses: `SUBMITTED`, `UNDER_REVIEW`, `INSPECTION_SCHEDULED`, `INSPECTED`, `APPROVED`, `REJECTED`, `REPAIR_IN_PROGRESS`, `REPLACED`, `REFUNDED`, `CLOSED`, `CANCELLED`.
- Charge statuses: `NOT_REQUIRED`, `PENDING`, `PAID`, `WAIVED`.

## W13 Customer support
1. Buyer `POST /api/v1/support/tickets` -> `OPEN`; `POST /support/tickets/{id}/messages` adds buyer message.
2. Admin `GET /admin/support/tickets`, `POST /admin/support/tickets/{id}/messages` adds reply/internal note; non-internal reply on `OPEN` -> `IN_PROGRESS`.
3. Admin `PATCH /admin/support/tickets/{id}/status` -> `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED` (cannot jump `OPEN -> CLOSED`); status change notifies buyer (`SUPPORT_TICKET`).
4. Buyer cannot message on `RESOLVED`/`CLOSED` (`409 TICKET_CLOSED`).

## W14 Admin management
- Users/staff/roles/permissions: M01 endpoints.
- Catalog/inventory/pricing: M02–M04 endpoints.
- Orders/payments: M05–M06 endpoints.
- Operations content and procurement: M07 endpoints.
- Support/returns/warranty/notifications: M08 endpoints.
- Reports: M09 endpoints.
- All require `ROLE_ADMIN` at gateway and matching permission at service.

## W15 Reporting and analytics
1. Admin `GET /api/v1/admin/analytics/overview` and domain endpoints (`customers`, `catalog`, `inventory`, `orders`, `payments`, `acquisitions`, `support`, `notifications`).
2. `GET /api/v1/admin/reports/overview`, `GET /api/v1/admin/reports/{reportType}`.
3. `GET /api/v1/admin/reports/snapshots/history`.
4. `GET /api/v1/admin/reports/{reportType}/export?format=pdf|xlsx` -> file download.

---

# Business rules and status transitions (confirmed)

## Account states
`PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `DEACTIVATED`. Status change and permission change bump token version.

## Order states
`PENDING_PAYMENT`, `CONFIRMED`, `PACKED`, `SHIPPED`, `DELIVERED`, `CANCELLED`.
- Admin transitions: `PENDING_PAYMENT -> CANCELLED`; `CONFIRMED -> PACKED | CANCELLED`; `PACKED -> SHIPPED`; `SHIPPED -> DELIVERED`; `DELIVERED`/`CANCELLED` terminal.
- Buyer cancel: only `PENDING_PAYMENT` or `CONFIRMED`.
- Shipment statuses: `PENDING`, `READY_FOR_PICKUP`, `PICKED_UP`, `DISPATCHED`, `IN_TRANSIT`, `DELIVERED`, `CANCELLED` with the transition matrix in W10.

## Payment states
Purchase: `PROCESSING`, `PAID_PENDING_CONFIRMATION`, `SUCCESS`, `FAILED`, `PENDING_COD`, `PARTIALLY_REFUNDED`, `REFUNDED`.
- Only `PENDING_PAYMENT` orders can start a payment; one active payment blocks another.
- COD goes to `PENDING_COD` and confirms the order; no verification.
- Online payment verify: `PROCESSING`/`PAID_PENDING_CONFIRMATION` -> success states; repeat verify on `SUCCESS` is idempotent; `FAILED` cannot verify.
- Refund: `PROCESSING`, `COMPLETED`, `FAILED`.
- Selling payment: `COMPLETED`, `FAILED`.

## Inventory and reservation
- Availability is computed from serialized and quantity stock; `purchasable` reflects availability.
- Internal reservation create/commit/release; expiry cannot reverse a completed sale; reservation mismatches return `409 RESERVATION_STOCK_MISMATCH`; insufficient stock returns `409 INSUFFICIENT_STOCK`.
- Device lifecycle: `INTAKE_PENDING`, `REFURBISHMENT_REQUIRED`, `REFURB_IN_PROGRESS`, `QUALITY_APPROVAL`, `AVAILABLE`, `RESERVED`, `SOLD`, `SCRAPPED`.
- Source types: `SUPPLIER_STOCK`, `CUSTOMER_ACQUISITION`; grades `NEW`, `USED`, `GRADE_A`, `GRADE_B`, `GRADE_C`, `SCRAP`.

## Selling request (acquisition) statuses
20 statuses: `SUBMITTED`, `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `VISIT_SCHEDULED`, `INSPECTION_IN_PROGRESS`, `INSPECTION_COMPLETED`, `OFFER_MADE`, `CUSTOMER_ACCEPTED`, `DEVICE_COLLECTED`, `PAYMENT_PENDING`, `PAYMENT_COMPLETED`, `COMPLETED`, `REJECTED`, `CUSTOMER_CANCELLED`, `CUSTOMER_UNAVAILABLE`, `VISIT_RESCHEDULED`, `OFFER_DECLINED`, `INSPECTION_FAILED`, `PAYMENT_FAILED`.
- Generic admin targets limited to `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `CUSTOMER_UNAVAILABLE`, `REJECTED`, `CUSTOMER_CANCELLED`, `INSPECTION_FAILED`, `COMPLETED`.
- Offer states (`OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED`) have no API workflow.
- Inventory intake allowed only from `COMPLETED`; duplicate intake blocked.
- Buyer cancel allowed only in the first seven non-terminal working states.

## Support ticket statuses
`OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`; `OPEN -> CLOSED` blocked; messages blocked in `RESOLVED`/`CLOSED`; categories fixed to `ORDER`, `PAYMENT`, `SELLING`, `ACCOUNT`, `PRODUCT`, `OTHER`.

## Return statuses
`REQUESTED`, `PICKUP_SCHEDULED`, `INSPECTION_PENDING`, `INSPECTION_PASSED`, `INSPECTION_FAILED`, `NEEDS_FURTHER_REVIEW`, `APPROVED`, `REJECTED`, `REFUND_PROCESSING`, `REFUNDED`, `COMPLETED`, `CANCELLED` with rules in W11.

## Warranty claim statuses
`SUBMITTED`, `UNDER_REVIEW`, `INSPECTION_SCHEDULED`, `INSPECTED`, `APPROVED`, `REJECTED`, `REPAIR_IN_PROGRESS`, `REPLACED`, `REFUNDED`, `CLOSED`, `CANCELLED` with rules in W12.

## Repair statuses
`REQUESTED`, `CONFIRMED`, `UNDER_DIAGNOSIS`, `AWAITING_CUSTOMER_APPROVAL`, `REPAIR_IN_PROGRESS`, `QUALITY_CHECK`, `COMPLETED`, `CANCELLED`. Buyer estimate decision only in `AWAITING_CUSTOMER_APPROVAL`.

## Supplier/procurement statuses
- Purchase order: `DRAFT`, `APPROVED`, `PARTIALLY_RECEIVED`, `RECEIVED`, `CANCELLED`. Approval only from `DRAFT`; cancel blocked after receipts or from `RECEIVED`/`CANCELLED`.
- Supplier payment: `RECORDED`, `RECONCILED`, `FAILED`. Failed payment cannot be reconciled.
- PO receipt idempotency: same key returns prior result; different body with same key -> `409 IDEMPOTENCY_KEY_REUSED`.

## Role and permission rules
- Gateway: `/admin/**` requires `ROLE_ADMIN`; buyer paths require `ADMIN` or `BUYER`; controllers may narrow to `BUYER` (wishlist, buyer orders/payments, repairs, selling requests, support, returns, warranty) or `ADMIN` (support admin, marketplace).
- Admin service permissions are "any one of" sets listed per module. `ADMIN` seeded role has all codes; removing a code from the role or adding a deny returns 403.
- `ADMIN` is not a buyer; buyer-only endpoints (wishlist, `/orders`, `/repairs`, `/support/tickets`, `/returns`, `/warranty/claims`) require `BUYER`. Some buyer endpoints may also be reachable by ADMIN where gateway allows both, but controller role checks decide.
- Buyer accounts never get permission codes.

## Idempotency and duplicate handling
- `POST /checkout/orders`: optional `Idempotency-Key`; duplicate same body returns same result; different body -> `409 IDEMPOTENCY_KEY_REUSED`; in progress -> `409 ORDER_IN_PROGRESS`.
- `POST /payments`: optional `Idempotency-Key`; duplicate same body returns prior payment; different body -> `409 IDEMPOTENCY_KEY_REUSED`.
- `POST /admin/payments/{paymentId}/refunds`: supports `Idempotency-Key`.
- PO receipts: `ReceiveRequest.idempotencyKey`; same key returns prior result; in progress or different body conflicts.
- Razorpay webhook: duplicate event id returns `DUPLICATE` and is not reprocessed; failed events may be retried.
- Payment verify: repeat call on `SUCCESS` returns same result without double confirmation.
- OTP: TTL 10 min, max 5 attempts, 60 s resend cooldown.

---

# Appendix: Controller and service class map

| Module | Controllers (base path in `services/<service>/.../controller/`) | Main services/repositories |
| --- | --- | --- |
| M01 | `AuthController`, `AccountSecurityController`, `AdminController`, `AdminCustomerController`, `AdminOutboxController`, `UserController`, `InternalIdentityController`, `JwksController` | `AuthServiceImpl`, `AccountSecurityServiceImpl`, `AdminIdentityServiceImpl`, `PermissionGroupServiceImpl`, `RolePermissionServiceImpl`, `UserProfileServiceImpl` |
| M02 | `CatalogController`, `CatalogExtController`, `AdminProductController`, `WishlistController`, `InternalCatalogController` | `CatalogServiceImpl`, `CatalogExtServiceImpl`, `WishlistServiceImpl`, catalog repositories |
| M03 | `AdminInventoryController`, `InventoryAvailabilityController`, `InternalInventoryController` | `InventoryServiceImpl`, `InventoryStockServiceImpl`, `RepairServiceImpl` |
| M04 | `CartController`, `PricingController`, `InternalPricingController`, `InternalPromotionController` | `CartCheckoutServiceImpl`, `PricingServiceImpl`, cart/checkout/pricing repositories |
| M05 | `OrderController`, `FulfillmentController`, `AdminOrderController`, `InternalOrderController`, `InternalGstReportController` | `OrderServiceImpl`, `FulfillmentServiceImpl`, `InvoiceServiceImpl`, `OrderRepository`, `FulfillmentRepository` |
| M06 | `PaymentController`, `AdminPaymentController`, `PaymentWebhookController`, `InternalPaymentController`, `InternalRefundController` | `PaymentServiceImpl`, `PaymentRepository`, `RazorpayClient` |
| M07 | `StoreController`, `AdminStoreController`, `RepairController`, `SellingRequestController`, `AdminSellingRequestController`, `AdminAppointmentController`, `AdminMarketplaceController`, `MediaContentController`, `InspectionChecklistController`, `CourierController`, `SupplierProcurementController`, `InternalAppointmentController`, `InternalSellingRequestController` | `SellingRequestRepository`, `AppointmentRepository`, `CourierRepository`/`CourierServiceImpl`, `SupplierProcurementRepository`, `MediaContentServiceImpl`, `InspectionChecklistServiceImpl`, `RepairServiceImpl`, `AcquisitionReportService` |
| M08 | `SupportController`, `AdminSupportController`, `ReturnsController`, `WarrantyController`, `NotificationAdminController`, `InternalSupportController` | `SupportRepository`, `ReturnsRepository`, `WarrantyRepository`, notification dispatch/template services |
| M09 | `AdminAnalyticsController`, `AdminBusinessReportController` | `BusinessReportService`, report snapshot repository |
| M10 | Gateway config/filters/`GatewaySecurityConfig`; Eureka app | — |

For field-level request/response details for every endpoint, see `docs/REVOCART_API_INTEGRATION_REFERENCE.md`. For screens and components, see `docs/REVOCART_FRONTEND_DEVELOPMENT_GUIDE.md`. For gaps, see `docs/REVOCART_BACKEND_FEATURE_GAP_ANALYSIS.md`.
