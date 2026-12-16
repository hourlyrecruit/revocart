# RevoCart API Inventory

**Audit date:** 2026-12-15
**Source:** Runtime/prod source controller extraction (`@RequestMapping`/method mappings), security annotations, DTO/validation inspection, gateway route config, smoke probes. **Total: 139 endpoints across 9 business services** (plus infra actuator/OpenAPI endpoints). No API contracts were changed.

**Column conventions:**
- **Auth** = gateway + service enforcement observed in code/runtime.
- **Validation** = Bean Validation (`@Valid`) or manual service validation; all params are query/path unless body/multipart noted.
- **Downstream/DB** = owned DB or internal service call.
- **Tests** = automated test coverage found in module; runtime smoke status noted separately. "Foundation only" means module has only context/foundation tests (no endpoint behavior assertions).

---

## 1. Cross-Cutting API Standards (As Implemented)

| Concern | Finding |
|---|---|
| Base paths | `/api/v1/**` public/admin/buyer; `/internal/v1/**` internal-only (never via gateway; Spring Security permits at filter chain, controller validates `X-Internal-Token` constant-time) |
| Error body | Similar `ErrorResponse` shape (`timestamp`, `status`, `code`, `message`, `path`, `correlationId`, `fieldErrors`) per service, but status mapping inconsistent |
| Status codes | Success: 200/201/204 as per controller; validation example 400 `INVALID_PRODUCT_TYPE`; auth login invalid 401 `AUTH_INVALID_CREDENTIALS`; unverified 403 `AUTH_ACCOUNT_NOT_VERIFIED`; ownership 404; state conflict 409 `INVALID_ORDER_TRANSITION`; **defect:** malformed query (`page=abc`) 500, missing required param 500, internal invalid token identity 500, unimplemented routed paths 500 instead of 404 |
| Versioning | URI path `/api/v1` (internal `/internal/v1`); no header versioning |
| Pagination | Mixed `PageResponse` records with `content/page/size/totalElements/totalPages/first/last` per service; defaults vary (10/12/20); most services clamp size 1..100; catalog/others may not clamp consistently |
| Validation | Bean Validation only identity (15 `@Valid` files) and catalog (2); other modules manual checks in service methods (records/maps); no `@Valid` elsewhere |
| OpenAPI | Springdoc 3.2.0; identity `/v3/api-docs` 200 OpenAPI 3.1.0; gateway `/v3/api-docs` 200 OpenAPI 3.1.0; Swagger UI permitted; reporting docs unavailable (service down) |
| Gateway routes | 9 routes with `lb://`; multiple routed prefixes have no controllers (see §13 Route Gaps) |
| Admin/customer separation | Gateway `/api/v1/admin/**` → `ADMIN`; commerce group → `ADMIN`/`BUYER`; service method `@PreAuthorize` enforces `BUYER`-only or `ADMIN`-only (e.g., buyer cart/orders/selling-requests vs admin views); identity admin uses authority permissions (`IDENTITY_*`) |
| Correlation | Gateway resolves/injects `X-Correlation-Id`; services propagate/MDC log |

---

## 2. Identity Service — 19 endpoints

`revocart-identity-service`; controller package `com.revocart.identity.controller`. DTOs are records in `dto/request`; `@Valid` on most request bodies.

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| POST | `/api/v1/admin/staff-users` | `AdminController.createStaffUser` | `hasAuthority('IDENTITY_STAFF_CREATE')` (ADMIN) | `@Valid CreateStaffUserRequest` (name/email/phone/password constraints) | 201 staff user; 400/403/409 | Identity DB | `AdminControllerTest`, `AdminIdentityServiceImplTest` |
| PUT | `/api/v1/admin/users/{userId}/permissions` | `AdminController.updateUserPermissions` | `IDENTITY_PERM_MANAGE` | `@Valid UpdateUserPermissionsRequest` | 200; 400/403/404 | Identity DB | `AdminIdentityServiceImplTest`, `RolePermission*` |
| POST | `/api/v1/admin/users/{userId}/status` | `AdminController.updateUserStatus` | `IDENTITY_USER_STATUS` | `@Valid UpdateUserStatusRequest` (target status, audit reason required) | 200; 400/403/404 | Identity DB; outbox `UserAccountStatusChanged` | `AdminIdentityServiceImplTest`, ITs |
| GET | `/api/v1/admin/roles/{roleCode}/permissions` | `AdminController.getRolePermissions` | `IDENTITY_ROLE_PERM_READ` | path `PublicRole` enum | 200; 400/403/404 | Identity DB | `AdminControllerTest`, `RolePermissionServiceImplTest` |
| PUT | `/api/v1/admin/roles/{roleCode}/permissions` | `AdminController.updateRolePermissions` | `IDENTITY_ROLE_PERM_MANAGE` | `@Valid UpdateRolePermissionsRequest` | 200; 400/403/404 | Identity DB; admin lockout guard | `AdminControllerTest`, `AdminLockoutIT` |
| GET | `/api/v1/admin/customers` | `AdminCustomerController.listCustomers` | `hasRole('ADMIN')` | query/status/page/size (no Bean Validation) | 200 paginated; 400/403 | Identity DB | `AdminControllerTest`/IT? (foundation) |
| GET | `/api/v1/admin/outbox-events/failed` | `AdminOutboxController.listFailed` | `IDENTITY_OUTBOX_READ` | filters + `@PageableDefault(size=20)` | 200 page; 403 | Identity DB | `AdminOutboxControllerTest`, `OutboxReplayIT` |
| GET | `/api/v1/admin/outbox-events/{eventId}` | `AdminOutboxController.getEvent` | `IDENTITY_OUTBOX_READ` | path UUID | 200/404; 403 | Identity DB | `AdminOutboxControllerTest` |
| POST | `/api/v1/admin/outbox-events/{eventId}/replay` | `AdminOutboxController.replay` | `IDENTITY_OUTBOX_REPLAY` | `@Valid(required=false) OutboxReplayRequest` | 200 replay response; 400/403/404/409 | Identity DB + audit + outbox | `AdminOutboxControllerTest`, `OutboxReplayIT` |
| POST | `/api/v1/auth/register` | `AuthController.register` | Public | `@Valid RegisterRequest` (name 2–150, email, E.164 phone, password 8–128, requestedRole) | 201 `PENDING_VERIFICATION`; 400/409 | Identity DB; enqueue outbox registration | `AuthControllerTest`, `AuthServiceImplTest`, `IdentityAuthFlowIT` |
| POST | `/api/v1/auth/otp/request` | `AuthController.requestOtp` | Public (rate-limited) | `@Valid OtpRequest` (target, channel, purpose) | 200 OTP response (may include `devCode` only when configured); 400/429? | Identity DB; enqueue `OtpRequested` | `AuthControllerTest`, `AuthServiceImplTest`, `AuthRateLimit*IT` |
| POST | `/api/v1/auth/otp/verify` | `AuthController.verifyOtp` | Public | `@Valid OtpVerifyRequest` (6-digit pattern) | 200 tokens; 400/401 | Identity DB; activate account | `AuthControllerTest`, `AuthServiceImplTest`, `IdentityAuthFlowIT` |
| POST | `/api/v1/auth/login` | `AuthController.login` | Public (rate-limited) | `@Valid LoginRequest` (identifier, password) | 200 tokens; 401 `AUTH_INVALID_CREDENTIALS`; 403 `AUTH_ACCOUNT_NOT_VERIFIED` | Identity DB | `AuthControllerTest`, `AuthServiceImplTest`, ITs |
| POST | `/api/v1/auth/token/refresh` | `AuthController.refresh` | Public | `@Valid RefreshTokenRequest` (token non-blank) | 200 rotated tokens; 401 reuse/invalid | Identity DB | `AuthServiceImplTest`, ITs |
| POST | `/api/v1/auth/logout` | `AuthController.logout` | Authenticated (gateway requires auth too) | `@RequestBody(required=false) LogoutRequest` (no `@Valid`) | 204; 401 | Identity DB refresh revocation | `AuthControllerTest`, `AuthServiceImplTest` |
| GET | `/api/v1/auth/.well-known/jwks.json` | `JwksController.jwks` | Public | none | 200 JWK set | Identity in-memory key | `IdentityAuthFlowIT`/JWKS test? |
| GET | `/api/v1/users/me` | `UserController.me` | Authenticated JWT | none | 200 profile; 401 | Identity DB | `UserControllerTest` |
| PUT | `/api/v1/users/me` | `UserController.updateMe` | Authenticated JWT | `@Valid UpdateProfileRequest` (name/phone) | 200; 400/401 | Identity DB | `UserControllerTest` |
| GET | `/internal/v1/identity/stats` | `InternalIdentityController.stats` | `X-Internal-Token` required | header token | 200 stats with valid token; **500 instead of 403** for missing/wrong token (runtime verified) | Identity DB | `AdminControllerTest`? (`FoundationControllerTest`) — 500 bug untested |

**Runtime verified:** register 201, OTP request/verify/login 200, refresh rotation 200, reuse 401, logout 204 + refresh revoked, profile GET/PUT 200, buyer admin denial 403, admin customers 200, internal valid 200/invalid 500, atomic IT coverage.

---

## 3. Catalog & Search Service — 11 endpoints

`revocart-catalog-search-service`; `CatalogService.ProductRequest` nested record validated with annotations (`sku` required ≤64, `name` required ≤200, etc.).

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/products` | `AdminProductController.listProducts` | `hasRole('ADMIN')` | query/category/brand/productType/status/sort(default newest)/page(0)/size(20) — no Bean Validation; sort whitelist fallback | 200 page; **500 for `page=abc`** | PostgreSQL `catalog_products` | Foundation only (3 module tests) |
| GET | `/api/v1/admin/products/stats` | `AdminProductController.stats` | `ADMIN` | none | 200 stats map | DB | Foundation only |
| POST | `/api/v1/admin/products` | `AdminProductController.create` | `ADMIN` | `@Valid CatalogService.ProductRequest` (SKU/name/brand/category/productType constraints; USED rejected `INVALID_PRODUCT_TYPE` 400) | 201 product; 400/409 | DB | Foundation only; runtime 201 verified |
| PUT | `/api/v1/admin/products/{id}` | `AdminProductController.update` | `ADMIN` | path UUID + `@Valid ProductRequest` (null stock preserves existing) | 200; 400/404 | DB | Foundation only |
| GET | `/api/v1/products` | `CatalogController.listProducts` | Public (gateway + security permit GET) | query/category/brand/productType/sort(default featured)/page(0)/size(12) | 200 page active only; **500 on bad page type** | DB `LIKE` search | Foundation only; runtime list 200/bad page 500 |
| GET | `/api/v1/products/{id}` | `CatalogController.getProduct` | Public | path UUID | 200 active product; 404 | DB | Foundation only; runtime detail 200 |
| GET | `/api/v1/categories` | `CatalogController.categories` | Public | none | 200 facets | DB distinct | Foundation only; runtime 200 |
| GET | `/api/v1/brands` | `CatalogController.brands` | Public | none | 200 facets | DB distinct | Foundation only; runtime 200 |
| GET | `/internal/v1/catalog/stats` | `InternalCatalogController.stats` | `X-Internal-Token` token required | header token | 200 stats; 403 wrong/missing | DB | Foundation only; runtime valid 200/wrong 403 |
| GET | `/internal/v1/catalog/products/{id}` | `InternalCatalogController.getProduct` | token required | path UUID + token | 200 product (any status); 403/404 | DB | Foundation only; runtime valid 200 |
| POST | `/internal/v1/catalog/products/{id}/stock` | `InternalCatalogController.adjustStock` | token required | `StockChangeRequest` body; manual delta !=0 / non-negative outcome check | 200; 400/403/404/409 | DB atomic update | Foundation only; used in smoke |

---

## 4. Inventory & Refurbishment Service — 19 endpoints

`revocart-inventory-refurb-service`; service DTO records inside `InventoryService` (manual validation; no `@Valid`). Public availability GETs permitted at gateway/security. Internal token constant-time check verified 403 on wrong/missing.

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/inventory/devices` | `AdminInventoryController.listDevices` | `ADMIN` | status/sourceType/conditionGrade/warehouseId/catalogProductId/query/page(0)/size(20) | 200 page | DB | `InventoryApiSecurityTest`, foundation |
| GET | `/api/v1/admin/inventory/devices/{id}` | `AdminInventoryController.getDevice` | `ADMIN` | path UUID | 200 detail; 404 | DB | `InventoryApiSecurityTest`? |
| GET | `/api/v1/admin/inventory/stats` | `AdminInventoryController.stats` | `ADMIN` | none | 200 stats | DB | Foundation; runtime 200 |
| POST | `/api/v1/admin/inventory/supplier-stock` | `AdminInventoryController.createSupplierStock` | `ADMIN` | `SupplierStockRequest` manual validation | 201 receipt/devices; 400/409 | DB | Foundation; runtime 201 |
| POST | `/api/v1/admin/inventory/devices/{id}/inspection` | `AdminInventoryController.inspect` | `ADMIN` | `InspectionRequest` manual | 200 detail; 400/404/409 | DB | Foundation; runtime 200 |
| POST | `/api/v1/admin/inventory/devices/{id}/quality-checks` | `AdminInventoryController.qualityCheck` | `ADMIN` | `QualityCheckRequest` manual | 200; 400/404/409 | DB | `InventoryStatusTest`; runtime 200 |
| POST | `/api/v1/admin/inventory/devices/{id}/refurbishment/start` | `AdminInventoryController.startRefurbishment` | `ADMIN` | `RefurbishmentStartRequest` manual | 200; 400/404/409 | DB | `InventoryStatusTest` |
| POST | `/api/v1/admin/inventory/devices/{id}/refurbishment/complete` | `AdminInventoryController.completeRefurbishment` | `ADMIN` | optional `RefurbishmentCompleteRequest` | 200; 400/404/409 | DB | Foundation only |
| POST | `/api/v1/admin/inventory/devices/{id}/approve` | `AdminInventoryController.approve` | `ADMIN` | optional `ApproveRequest` | 200; 400/404/409/503 | DB + Catalog stock adjust | Foundation; runtime 200 |
| POST | `/api/v1/admin/inventory/devices/{id}/scrap` | `AdminInventoryController.scrap` | `ADMIN` | `ScrapRequest` manual | 200; 400/404/409/503 | DB + Catalog stock adjust | Foundation only |
| POST | `/api/v1/admin/inventory/devices/{id}/move` | `AdminInventoryController.move` | `ADMIN` | `MoveRequest` manual | 200; 400/404/409 | DB | Foundation only |
| GET | `/api/v1/admin/inventory/warehouses` | `AdminInventoryController.listWarehouses` | `ADMIN` | none | 200 list | DB | Foundation only |
| POST | `/api/v1/admin/inventory/warehouses` | `AdminInventoryController.createWarehouse` | `ADMIN` | `WarehouseRequest` manual | 201; 400/409 | DB | Foundation; runtime 201 |
| GET | `/internal/v1/inventory/stats` | `InternalInventoryController.stats` | `X-Internal-Token` token | header token | 200; 403 | DB | Foundation; runtime 200/403 |
| GET | `/internal/v1/inventory/availability/{catalogProductId}` | `InternalInventoryController.availabilityForProduct` | token | path UUID + token | 200; 403 | DB | Foundation; runtime 200 |
| POST | `/internal/v1/inventory/acquired-devices` | `InternalInventoryController.intakeAcquiredDevice` | token | `AcquiredDeviceIntakeRequest` manual; idempotent by sellingRequestId | 201/200 intake device; 400/403/409 | DB | Foundation; runtime intake created |
| GET | `/internal/v1/inventory/acquired-devices/{sellingRequestId}` | `InternalInventoryController.getAcquiredDevice` | token | path UUID + token | 200/404; 403 | DB | Foundation; runtime 200 |
| GET | `/api/v1/inventory/availability/{catalogProductId}` | `InventoryAvailabilityController.availabilityForProduct` | Public GET | path UUID | 200 availability; 400 | DB | Foundation; runtime 200 |
| GET | `/api/v1/inventory/availability` | `InventoryAvailabilityController.batchAvailability` | Public GET | `@RequestParam List<UUID> productIds` required; missing → **500** (runtime) | 200 batch; **500 missing param** | DB | Foundation; runtime 200 list / 500 missing |

---

## 5. Pricing & Checkout Service — 7 endpoints

`revocart-pricing-checkout-service`; `CartController`; all `hasRole('BUYER')`; request records `AddItemRequest`, `UpdateItemRequest`, `CheckoutRequest` (manual validation; no `@Valid`).

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/carts` | `CartController.getCart` | `BUYER` | none | 200 cart | DB `carts`/`cart_items` (+catalog on add/preview) | Foundation only (3 module tests) |
| POST | `/api/v1/carts/items` | `CartController.addItem` | `BUYER` | `AddItemRequest` (productId, quantity>=1 manual) | 201 cart; 400/404/409/503 | DB + Catalog product lookup | Foundation only; runtime 201 |
| PATCH | `/api/v1/carts/items/{itemId}` | `CartController.updateItem` | `BUYER` | path UUID + `UpdateItemRequest` (quantity) | 200; 400/404 | DB | Foundation only |
| DELETE | `/api/v1/carts/items/{itemId}` | `CartController.removeItem` | `BUYER` | path UUID | 200 cart; 404 | DB | Foundation only |
| DELETE | `/api/v1/carts` | `CartController.clearCart` | `BUYER` | none | 200/204; 401 | DB | Foundation only |
| GET | `/api/v1/checkout/preview` | `CartController.preview` | `BUYER` | none | 200 preview; 503? | DB + Catalog product lookup | Foundation only; runtime 200 |
| POST | `/api/v1/checkout/orders` | `CartController.placeOrder` | `BUYER` | `CheckoutRequest` shipping/contact fields manual | 201 order summary; 400/404/409/502/503 | DB + Catalog stock adjust + Orders create (compensation) | Foundation only; runtime 201 |

---

## 6. Orders & Fulfillment Service — 10 endpoints

`revocart-order-fulfillment-service`; `OrderService.UpdateStatusRequest` manual; state machine enforced in service (invalid transition 409 `INVALID_ORDER_TRANSITION` verified).

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/orders` | `AdminOrderController.list` | `ADMIN` | status/query/page(0)/size(20) | 200 page | DB | Foundation only (3 module tests) |
| GET | `/api/v1/admin/orders/{id}` | `AdminOrderController.get` | `ADMIN` | path UUID | 200; 404 | DB | Foundation only |
| POST | `/api/v1/admin/orders/{id}/status` | `AdminOrderController.updateStatus` | `ADMIN` | path UUID + `OrderService.UpdateStatusRequest` (target status manual) | 200; 400/404/409 `INVALID_ORDER_TRANSITION` | DB + Catalog stock restore on cancel | Foundation only; runtime transitions/invalid 409 verified |
| POST | `/internal/v1/orders` | `InternalOrderController.create` | token | `CreateOrderRequest` manual | 201; 400/403 | DB | Foundation only; runtime via checkout |
| GET | `/internal/v1/orders/{id}` | `InternalOrderController.get` | token | path UUID + token | 200; 403/404 | DB | Foundation only; runtime via payment |
| POST | `/internal/v1/orders/{id}/payment-confirmed` | `InternalOrderController.paymentConfirmed` | token | `PaymentConfirmationRequest` manual (actorId/paymentId/ref) | 200; 400/403/404/409 | DB + Notification internal client (best effort) | Foundation only; runtime via payment |
| GET | `/internal/v1/orders/stats` | `InternalOrderController.stats` | token | header token | 200; 403 | DB | Foundation only; runtime 200 |
| GET | `/api/v1/orders` | `OrderController.listOwn` | `BUYER` | status/query/page(0)/size(10) | 200 page own; 401 | DB | Foundation only; runtime 200 |
| GET | `/api/v1/orders/{id}` | `OrderController.getOwn` | `BUYER` | path UUID | 200 own; 404 other buyer (verified) | DB | Foundation only; runtime 200/404 |
| POST | `/api/v1/orders/{id}/cancel` | `OrderController.cancelOwn` | `BUYER` | path UUID | 200; 404/409; restores stock; **no payment refund** | DB + Catalog restore stock | Foundation only; runtime 200 verified |

---

## 7. Payment & Settlement Service — 8 endpoints

`revocart-payment-service`; DTO records in `PaymentService` (manual validation); buyer ownership verified; webhook matchers exist without handlers.

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/payments` | `AdminPaymentController.list` | `ADMIN` | type(ALL/PURCHASE/SELLING)/status/query/page/size | 200 page; 400 | DB union purchase/selling | Foundation only (3 module tests); runtime 200 |
| GET | `/internal/v1/payments/stats` | `InternalPaymentController.stats` | token | header token | 200; 403 | DB | Foundation; runtime 200 |
| POST | `/internal/v1/selling-payments` | `InternalPaymentController.recordSellingPayment` | token | `SellingPaymentRecordRequest` manual validation | 200 payment record; 400/403 | DB | Foundation; runtime 200 via operations |
| GET | `/internal/v1/selling-payments` | `InternalPaymentController.listSellingForRequest` | token | requestId required query + token | 200 list; 400/403 | DB | Foundation; runtime 200 |
| GET | `/api/v1/payments` | `PaymentController.listOwn` | `BUYER` | status/page/size | 200 own page | DB | Foundation; runtime 200 |
| GET | `/api/v1/payments/{id}` | `PaymentController.getOwn` | `BUYER` | path UUID | 200 own; 404 other (verified) | DB | Foundation; runtime 200/404 |
| POST | `/api/v1/payments` | `PaymentController.create` | `BUYER` | `CreatePaymentRequest` (orderId, method manual validation) | 201 simulated payment; 400/404/409/502/503 | DB + Orders get/confirm | Foundation; runtime 201 SIM- verified |
| GET | `/api/v1/selling-payments` | `PaymentController.listSellingOwn` | `BUYER` | requestId/status/page/size | 200 own page | DB | Foundation; runtime 200 |

**Unimplemented permitted path:** `/api/v1/webhooks/payments/**` (gateway + service permit; no controller; runtime fake path 500).

---

## 8. Operations Service — 40 endpoints

`revocart-operations-service`; controllers: AdminAppointmentController (4), AdminSellingRequestController (14), AdminStoreController (4), InternalAppointmentController (5), InternalSellingRequestController (2), SellingRequestController (8, `hasRole('BUYER')`), StoreController (3, public GET). Service DTO records/manual validation; multipart upload; local filesystem storage; admin/buyer ownership.

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/appointments` | `AdminAppointmentController.list` | `ADMIN` | status/storeId/from/to/query/page(0)/size(20) | 200 page; 400 | DB | Foundation only (12 module tests incl `SellingRequestApiSecurityTest`, `AcquisitionStatusTest`) |
| GET | `/api/v1/admin/appointments/{id}` | `AdminAppointmentController.get` | `ADMIN` | path UUID | 200; 404 | DB | Foundation only |
| PATCH | `/api/v1/admin/appointments/{id}/reschedule` | `AdminAppointmentController.reschedule` | `ADMIN` | `RescheduleBody` manual | 200; 400/404 | DB | Foundation only |
| PATCH | `/api/v1/admin/appointments/{id}/status` | `AdminAppointmentController.updateStatus` | `ADMIN` | `AppointmentService.UpdateStatusRequest` manual | 200; 400/404/409 | DB | Foundation only |
| GET | `/api/v1/admin/selling-requests` | `AdminSellingRequestController.list` | `ADMIN` | status/visitType/query/from/to/page/size | 200 page | DB | `SellingRequestApiSecurityTest`; runtime 200 |
| GET | `/api/v1/admin/selling-requests/{id}` | `AdminSellingRequestController.get` | `ADMIN` | path UUID | 200; 404 | DB | `SellingRequestApiSecurityTest` |
| POST | `/api/v1/admin/selling-requests/{id}/status` | `AdminSellingRequestController.updateStatus` | `ADMIN` | `StatusUpdateRequest` manual | 200; 400/404/409 | DB; notifications best-effort | `AcquisitionStatusTest`; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/notes` | `AdminSellingRequestController.addNotes` | `ADMIN` | `NotesRequest` manual | 200; 400/404 | DB | Foundation only |
| POST | `/api/v1/admin/selling-requests/{id}/messages` | `AdminSellingRequestController.addMessage` | `ADMIN` | `MessageRequest` manual | 200; 400/404 | DB; notifications | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/schedule` | `AdminSellingRequestController.schedule` | `ADMIN` | `ScheduleRequest` manual | 200; 400/404/409 | DB + internal appointment/service | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/inspection/start` | `AdminSellingRequestController.startInspection` | `ADMIN` | optional `StartInspectionRequest` | 200; 400/404/409 | DB | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/inspection/complete` | `AdminSellingRequestController.completeInspection` | `ADMIN` | `CompleteInspectionRequest` manual | 200; 400/404/409 | DB | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/offer` | `AdminSellingRequestController.makeOffer` | `ADMIN` | `OfferRequest` manual | 200; 400/404/409 | DB; notification | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/collect` | `AdminSellingRequestController.collect` | `ADMIN` | optional `CollectRequest` | 200; 400/404/409 | DB | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/payment/initiate` | `AdminSellingRequestController.initiatePayment` | `ADMIN` | path UUID | 200; 400/404/409 | DB | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/payment/record` | `AdminSellingRequestController.recordPayment` | `ADMIN` | `RecordPaymentRequest` manual | 200; 400/404/409/502/503 | DB + Payment internal record | Foundation only; runtime 200 |
| POST | `/api/v1/admin/selling-requests/{id}/attachments` | `AdminSellingRequestController.uploadAttachment` | `ADMIN` | multipart file + optional attachmentType; 10MB, MIME allowlist | 201; 400/413/404 | DB + local FS | Foundation only |
| GET | `/api/v1/admin/selling-requests/{id}/attachments/{attachmentId}/download` | `AdminSellingRequestController.downloadAttachment` | `ADMIN` | path UUIDs | 200 file; 404 | DB + local FS | Foundation only |
| GET | `/api/v1/admin/stores` | `AdminStoreController.list` | `ADMIN` | none | 200 | DB | Foundation only |
| GET | `/api/v1/admin/stores/{id}` | `AdminStoreController.get` | `ADMIN` | path UUID | 200; 404 | DB | Foundation only |
| POST | `/api/v1/admin/stores` | `AdminStoreController.create` | `ADMIN` | `StoreService.StoreRequest` manual | 201; 400/409 | DB | Foundation only |
| PUT | `/api/v1/admin/stores/{id}` | `AdminStoreController.update` | `ADMIN` | path UUID + `StoreRequest` | 200; 400/404 | DB | Foundation only |
| POST | `/internal/v1/appointments` | `InternalAppointmentController.upsert` | token | `UpsertAppointmentRequest` manual | 200/201; 400/403 | DB | Foundation only; runtime 200 |
| GET | `/internal/v1/appointments/by-request/{sellingRequestId}` | `InternalAppointmentController.byRequest` | token | path UUID + token | 200; 403/404 | DB | Foundation only |
| GET | `/internal/v1/appointments/stats` | `InternalAppointmentController.stats` | token | header token | 200; 403 | DB | Foundation only; runtime 200 |
| GET | `/internal/v1/stores/{id}` | `InternalAppointmentController.getStore` | token | path UUID + token | 200; 403/404 | DB | Foundation only |
| GET | `/internal/v1/stores/{id}/slots` | `InternalAppointmentController.slots` | token | path UUID + date param + token | 200; 400/403 | DB | Foundation only |
| GET | `/internal/v1/selling-requests/stats` | `InternalSellingRequestController.stats` | token | header token | 200; 403 | DB | Foundation only; runtime 200 |
| GET | `/internal/v1/selling-requests/{id}` | `InternalSellingRequestController.get` | token | path UUID + token | 200; 403/404 | DB | Foundation only; runtime 200 |
| POST | `/api/v1/selling-requests` | `SellingRequestController.create` | `hasRole('BUYER')` | `CreateSellingRequest` manual | 201; 400/401 | DB | `SellingRequestApiSecurityTest`; runtime 201 |
| GET | `/api/v1/selling-requests` | `SellingRequestController.listOwn` | `BUYER` | status/query/page(0)/size(10) | 200 own page | DB | `SellingRequestApiSecurityTest`; runtime 200 |
| GET | `/api/v1/selling-requests/{id}` | `SellingRequestController.getOwn` | `BUYER` | path UUID | 200 own; 404 other buyer (verified) | DB | `SellingRequestApiSecurityTest`; runtime 200/404 |
| POST | `/api/v1/selling-requests/{id}/offer/accept` | `SellingRequestController.acceptOffer` | `BUYER` | optional `DecisionRequest` | 200; 400/404/409 | DB; notification | `AcquisitionStatusTest`; runtime 200 |
| POST | `/api/v1/selling-requests/{id}/offer/decline` | `SellingRequestController.declineOffer` | `BUYER` | optional `DecisionRequest` | 200; 400/404/409 | DB | `AcquisitionStatusTest` |
| POST | `/api/v1/selling-requests/{id}/cancel` | `SellingRequestController.cancelOwn` | `BUYER` | optional `CancelRequest` | 200; 400/404/409 | DB | `AcquisitionStatusTest` |
| POST | `/api/v1/selling-requests/{id}/attachments` | `SellingRequestController.uploadAttachment` | `BUYER` | multipart file + attachmentType; same upload validation | 201; 400/413/404 | DB + local FS | Foundation/API security? runtime JPEG 201, txt 400 |
| GET | `/api/v1/selling-requests/{id}/attachments/{attachmentId}/download` | `SellingRequestController.downloadAttachment` | `BUYER` | path UUIDs | 200 file; 404 | DB + local FS | Foundation only |
| GET | `/api/v1/stores` | `StoreController.list` | Public GET | optional city | 200 list | DB | Foundation only |
| GET | `/api/v1/stores/{id}` | `StoreController.get` | Public GET | path UUID | 200; 404 | DB | Foundation only |
| GET | `/api/v1/stores/{id}/slots` | `StoreController.slots` | Public GET | path UUID + date ISO | 200 slots; 400 | DB | Foundation only |

## 9. Support & Notification Service — 15 endpoints

`revocart-support-notification-service`; DTOs manual validation (`CreateTicketRequest`, `AddMessageRequest`, `UpdateStatusRequest`, `CreateNotificationRequest`). Notifications `hasAnyRole('BUYER','ADMIN')`.

| Method | Path | Controller.method | Auth/role | Request DTO & validation | Response / key errors | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/support/tickets` | `AdminSupportController.list` | `ADMIN` | status/query/page/size | 200 page | DB | Foundation only (3 module tests) |
| GET | `/api/v1/admin/support/tickets/{id}` | `AdminSupportController.get` | `ADMIN` | path UUID | 200; 404 | DB | Foundation only |
| PATCH | `/api/v1/admin/support/tickets/{id}/status` | `AdminSupportController.updateStatus` | `ADMIN` | `UpdateStatusRequest` manual | 200; 400/404 | DB | Foundation only; runtime 200 |
| POST | `/api/v1/admin/support/tickets/{id}/messages` | `AdminSupportController.addMessage` | `ADMIN` | `AddMessageRequest` manual | 200; 400/404 | DB | Foundation only; runtime 200 |
| POST | `/internal/v1/notifications` | `InternalSupportController.createNotification` | token | `CreateNotificationRequest` manual (userId/type/title/message required) | 201/200 notification; 400/403 | DB | Foundation only; runtime via orders/operations |
| GET | `/internal/v1/support/stats` | `InternalSupportController.supportStats` | token | header token | 200; 403 | DB | Foundation only; runtime 200 |
| GET | `/internal/v1/notifications/stats` | `InternalSupportController.notificationStats` | token | header token | 200; 403 | DB | Foundation only; runtime 200 |
| GET | `/api/v1/notifications` | `NotificationController.list` | `hasAnyRole('BUYER','ADMIN')` | unreadOnly/page/size | 200 own page | DB | Foundation only; runtime 200 |
| GET | `/api/v1/notifications/unread-count` | `NotificationController.unreadCount` | BUYER/ADMIN | none | 200 counts | DB | Foundation only; runtime 200 |
| PATCH | `/api/v1/notifications/{id}/read` | `NotificationController.markRead` | BUYER/ADMIN | path UUID | 200 own; 404 other | DB | Foundation only; runtime 200 |
| POST | `/api/v1/notifications/read-all` | `NotificationController.markAllRead` | BUYER/ADMIN | none | 200 updated count | DB | Foundation only; runtime 200 |
| GET | `/api/v1/support/tickets` | `SupportController.listOwn` | `hasRole('BUYER')` | status/page(0)/size(10) | 200 own page | DB | Foundation only; runtime 200 |
| POST | `/api/v1/support/tickets` | `SupportController.create` | `BUYER` | `CreateTicketRequest` manual | 201; 400 | DB | Foundation only; runtime 201 |
| GET | `/api/v1/support/tickets/{id}` | `SupportController.getOwn` | `BUYER` | path UUID | 200 own; 404 other (verified) | DB | Foundation only; runtime 200/404 |
| POST | `/api/v1/support/tickets/{id}/messages` | `SupportController.addMessage` | `BUYER` | `AddMessageRequest` manual | 200; 400/404 | DB | Foundation only; runtime 200 |

## 10. Reporting & Analytics Service — 10 endpoints

`revocart-reporting-service`; all `hasRole('ADMIN')` class-level; all read-only aggregation over internal stats; no request DTOs/query params; service **fails startup** (no runtime responses; gateway returns 503).

| Method | Path | Controller.method | Auth/role | Request/validation | Response / errors (code) | Downstream/DB | Tests |
|---|---|---|---|---|---|---|---|
| GET | `/api/v1/admin/analytics/overview` | `AdminAnalyticsController.overview` | `ADMIN` | none | `Overview` with sections + `degraded`; service down 503 runtime | Identity, catalog, inventory, orders, payments, operations, support internal stats | `AdminAnalyticsControllerTest`, `ReportingServiceTest`, foundation; **does not catch startup failure** |
| GET | `/api/v1/admin/analytics/customers` | `AdminAnalyticsController.customers` | `ADMIN` | none | Section; same | Identity `/internal/v1/identity/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/catalog` | `AdminAnalyticsController.catalog` | `ADMIN` | none | Section | Catalog `/internal/v1/catalog/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/inventory` | `AdminAnalyticsController.inventory` | `ADMIN` | none | Section | Inventory `/internal/v1/inventory/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/orders` | `AdminAnalyticsController.orders` | `ADMIN` | none | Section | Orders `/internal/v1/orders/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/payments` | `AdminAnalyticsController.payments` | `ADMIN` | none | Section | Payments `/internal/v1/payments/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/acquisitions` | `AdminAnalyticsController.acquisitions` | `ADMIN` | none | Section | Operations `/internal/v1/selling-requests/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/support` | `AdminAnalyticsController.support` | `ADMIN` | none | Section | Support `/internal/v1/support/stats` | Reporting tests |
| GET | `/api/v1/admin/analytics/notifications` | `AdminAnalyticsController.notifications` | `ADMIN` | none | Section | Support `/internal/v1/notifications/stats` | Reporting tests |
| GET | `/api/v1/admin/reports/overview` | `AdminAnalyticsController.reportsOverview` | `ADMIN` | none | Overview (same aggregation) | same | Reporting tests |

---

## 11. Endpoint Count Reconciliation

| Service | Endpoint count |
|---|---:|
| identity | 19 |
| catalog | 11 |
| inventory | 19 |
| pricing/checkout | 7 |
| orders | 10 |
| payments | 8 |
| operations | 40 |
| support/notifications | 15 |
| reporting | 10 |
| **Total** | **139** |

Infrastructure (not counted in 139): Eureka dashboard/actuator; Gateway actuator health/info/metrics/prometheus, `/v3/api-docs`, `/swagger-ui/**`; all service actuator endpoints (`/actuator/health/**`, `/actuator/info`, `/actuator/metrics`, `/actuator/prometheus`) and `/v3/api-docs`/Swagger UI.

---

## 12. Runtime-Verified Status & Error Behavior

| Probe | Result |
|---|---|
| Auth register (buyer) | 201 `PENDING_VERIFICATION` |
| Invalid login password | 401 `AUTH_INVALID_CREDENTIALS` |
| Login before OTP verify | 403 `AUTH_ACCOUNT_NOT_VERIFIED` |
| OTP request/verify/login | 200 (smoke had devCode exposed via smoke env) |
| Refresh rotation / old refresh reuse | 200 rotated / 401 `AUTH_REFRESH_TOKEN_REUSE_DETECTED` (+ new token invalidated) |
| Logout | 204; refresh 401; old access token still valid on `/users/me` 200 until expiry (security H-02) |
| Buyer admin route access | 403 gateway + direct identity; other service admin endpoints 403 by buyer |
| Unauth cart | 401 gateway |
| Cross-customer order/payment/selling request/ticket | 404 `ORDER_NOT_FOUND`/`PAYMENT_NOT_FOUND`/`SELLING_REQUEST_NOT_FOUND`/`TICKET_NOT_FOUND` |
| Catalog invalid productType | 400 `INVALID_PRODUCT_TYPE` |
| Catalog bad `page=abc` | **500** (expected 400) |
| Catalog bad sort | 200 (whitelist fallback) |
| Inventory missing `productIds` | **500** (expected 400) |
| Identity internal invalid/missing token | **500** (expected 403) |
| Other internal endpoints invalid/missing token | 403 `INTERNAL_TOKEN_INVALID` |
| Gateway raw internal paths | `/api/v1/internal/**` 401/403; `/internal/v1/identity/stats` 404 |
| Valid order/invalid transition | 200 / 409 `INVALID_ORDER_TRANSITION` |
| Payment create | 201 `SIM-…` gateway reference |
| Acquisition attachment JPEG / `.txt` | 201 / 400 `UNSUPPORTED_FILE_TYPE` |
| Routed unimplemented paths (`/search/phones`, `/pricing/products/{id}`, `/repairs`, `/admin/promotions`, `/webhooks/payments/fake`, `/webhooks/notifications/fake`) | **500** downstream generic error (expected 404/implemented) |
| Reporting overview via gateway | 503 (service startup failure) |
| Identity/gateway `/v3/api-docs` | 200 OpenAPI 3.1.0 |
| Identity/gateway `/actuator/metrics` & `/actuator/prometheus` unauth | 401 |
| Catalog `/actuator/health` | 503 DOWN (ES health indicator mismatch; REST APIs still work) |

---

## 13. Gateway Route Gaps & Contract Observations

- **Routed but no controller:** `/api/v1/search/**`, `/api/v1/admin/search/**` (catalog); `/api/v1/pricing/**` product pricing GET, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**` (pricing); `/api/v1/repairs/**`, `/api/v1/admin/workforce/**` (operations); `/api/v1/webhooks/fulfillment/**` (orders), `/api/v1/webhooks/payments/**` (payments), `/api/v1/webhooks/notifications/**` (support). All routed prefixes currently pass gateway role/public rules, then service returns 500 due generic exception handling.
- **No route for internal endpoints** (good): `/internal/**` not proxied; gateway denies `/api/v1/internal/**`.
- **OpenAPI:** identity and gateway docs accessible; service docs available for running services; no aggregate contract validation against gateway routes; reporting docs missing while down.
- **Response shapes:** per-service `PageResponse` records differ slightly in constructor/order but expose similar field names (`content,page,size,totalElements,totalPages,first,last`); some endpoints return `Map<String,Object>` (stats/overview) rather than typed schemas; frontend should consume OpenAPI per service/gateway carefully.
- **Validation/error inconsistency** documented above; no contract changes were made during audit.
