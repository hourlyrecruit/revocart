# RevoCart Inter-Service Communication Audit

**Audit date:** 2026-12-15
**Method:** Gateway config/security/filter review, internal controller token checks, `RestClient` client review, source scan for calls, runtime smoke through gateway + direct internal calls, Eureka runtime registry evidence. No new communication mechanisms were added.

---

## 1. Actual Communication Architecture

RevoCart uses **two distinct communication planes**:

1. **Client → Gateway → Service (Eureka load-balanced):** External/frontend traffic goes to `revocart-gateway` (port 8080). Gateway validates JWTs via identity JWKS, applies CORS/rate limits, strips client identity headers, injects verified `X-User-Id`/`X-User-Roles`/`X-User-Permissions`/`X-Staff-Id`, and routes via `lb://<service-name>` through Eureka discovery.
2. **Service → Service (direct HTTP `RestClient`):** Internal business calls use configured static base URLs (env vars defaulting to `http://localhost:<port>`) with `X-Internal-Token` header — **not** Eureka `lb://` load balancing and **not** Kafka for business communication.

**Runtime discovery evidence:** Eureka had 9 registered applications (eureka, gateway, identity, catalog, inventory, pricing, orders, payments, operations, support minus failed reporting). Reporting never registered because it failed startup.

---

## 2. Gateway Routes & Edge Configuration

Source: `infrastructure/revocart-gateway/src/main/resources/application.yml`, `GatewaySecurityConfig`, `IdentityContextGlobalFilter`, `GatewayRateLimitWebFilter`.

| Route id | Target (`lb://`) | Gateway path predicates | Notes |
|---|---|---|---|
| `identity-service` | `revocart-identity-service` | `/api/v1/auth/**`, `/api/v1/users/**`, `/api/v1/admin/staff-users/**`, `/api/v1/admin/users/**`, `/api/v1/admin/customers/**`, `/api/v1/admin/roles/**`, `/api/v1/admin/outbox-events/**` | Gateway `/api/v1/auth/**` public except logout authenticated; admin requires ADMIN |
| `catalog-search-service` | `revocart-catalog-search-service` | `/api/v1/categories/**`, `/api/v1/brands/**`, `/api/v1/products/**`, `/api/v1/search/**`, `/api/v1/admin/products/**`, `/api/v1/admin/search/**` | `/api/v1/search/**` and `/api/v1/admin/search/**` have **no service controllers** (500 downstream) |
| `inventory-refurb-service` | `revocart-inventory-refurb-service` | `/api/v1/inventory/**`, `/api/v1/admin/inventory/**` | Public GET availability; admin role for admin |
| `pricing-checkout-service` | `revocart-pricing-checkout-service` | `/api/v1/pricing/**`, `/api/v1/carts/**`, `/api/v1/checkout/**`, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**` | `/api/v1/pricing/products/**` public but no controller; `/admin/pricing`, `/admin/promotions` no controllers (500) |
| `order-fulfillment-service` | `revocart-order-fulfillment-service` | `/api/v1/orders/**`, `/api/v1/admin/orders/**`, `/api/v1/webhooks/fulfillment/**` | Webhook path permitted, no handler (500) |
| `payment-service` | `revocart-payment-service` | `/api/v1/payments/**`, `/api/v1/selling-payments/**`, `/api/v1/admin/payments/**`, `/api/v1/webhooks/payments/**` | Webhook path permitted, no handler (500) |
| `operations-service` | `revocart-operations-service` | `/api/v1/stores/**`, `/api/v1/repairs/**`, `/api/v1/selling-requests/**`, `/api/v1/admin/selling-requests/**`, `/api/v1/admin/stores/**`, `/api/v1/admin/appointments/**`, `/api/v1/admin/workforce/**` | `/api/v1/repairs/**` and `/api/v1/admin/workforce/**` no controllers (500) |
| `support-notification-service` | `revocart-support-notification-service` | `/api/v1/support/**`, `/api/v1/admin/support/**`, `/api/v1/notifications/**`, `/api/v1/webhooks/notifications/**` | Webhook path permitted, no handler (500) |
| `reporting-service` | `revocart-reporting-service` | `/api/v1/admin/analytics/**`, `/api/v1/admin/reports/**` | Runtime 503 because reporting fails startup |

**Edge settings:** `httpclient.connect-timeout: 3000`, `response-timeout: 15s`, `default-filters: RemoveRequestHeader=Cookie`; max header size 16KB. CORS allowed origin patterns `http://localhost:*`, methods GET/POST/PUT/PATCH/DELETE/OPTIONS, headers `*`, credentials true, exposed correlation ID/rate-limit/Retry-After headers. Rate limits: default 120/min, auth-login 10/min, auth-otp 5/min, checkout 20/min, payments 20/min; provider `auto` (Redis reactive Lua counter with in-memory fallback). Client key extraction prefers `X-Forwarded-For` then remote address (see Security Audit for trust-boundary concern).

**Gateway security rules:**
- Public: OPTIONS, `/actuator/health/**`, `/actuator/info`, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`, `/api/v1/auth/**` except logout, public GETs (`/api/v1/categories/**`, `/brands/**`, `/products/**`, `/search/**`, `/pricing/products/**`, `/stores/**`, `/inventory/availability/**`), `/api/v1/webhooks/**`.
- `/api/v1/auth/logout` authenticated; `/api/v1/internal/**` denied; `/api/v1/admin/**` requires ROLE_ADMIN; commerce/buyer group (`/selling-requests/**`, `/selling-payments/**`, `/carts/**`, `/checkout/**`, `/orders/**`, `/payments/**`, `/notifications/**`, `/support/**`) requires ADMIN or BUYER; any other exchange authenticated.
- No gateway route exposes `/internal/**`; runtime raw `/internal/v1/identity/stats` via gateway returned 404 and `/api/v1/internal/**` 401/403.
- Gateway strips untrusted client headers (`X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token` configured in `RevocartGatewayProperties`) before injecting JWT-derived headers. Runtime/convention: services independently validate JWT against JWKS (`RevocartJwtAuthenticationConverter`), except internal endpoints which are permitted by Spring Security and checked by controller code.

---

## 3. Inter-Service Dependency & Communication Matrix

All service-to-service calls are synchronous HTTP with `RestClient` + `X-Internal-Token`. No explicit connect/read timeouts, retries, rate limits, or circuit breakers are configured on any `RestClient`. Default base URLs are local ports overridable via env vars.

| Caller → Callee | Endpoint(s) | Trigger / Purpose | Client behavior / error mapping | Timeout / retry / CB | Runtime evidence |
|---|---|---|---|---|---|
| Inventory → Catalog | `GET /internal/v1/catalog/products/{id}`, `POST /internal/v1/catalog/products/{id}/stock` | Product validation/lookup; stock increment on approve / decrement on scrap | Maps 404 → `CATALOG_PRODUCT_NOT_FOUND`, 409 → `CATALOG_STOCK_CONFLICT`/similar, other 4xx/5xx → `CATALOG_SERVICE_ERROR` 502, `ResourceAccessException` → `CATALOG_SERVICE_UNAVAILABLE` 503 | None configured | Approve/stock tests via smoke worked |
| Pricing/Checkout → Catalog | `GET /internal/v1/catalog/products/{id}`, `POST /internal/v1/catalog/products/{id}/stock` | Product price/stock lookup; stock decrement during checkout | Maps 404 product, 409 `INSUFFICIENT_STOCK`, 502 catalog error, 503 unavailable | None configured | Cart add/preview/order stock verified (5→4 after order) |
| Pricing/Checkout → Orders | `POST /internal/v1/orders` | Create order from checkout | Non-2xx → 502 `ORDER_SERVICE_ERROR`; access error → 503 `ORDER_SERVICE_UNAVAILABLE` | None configured | Order placement 201 verified |
| Orders → Catalog | `POST /internal/v1/catalog/products/{id}/stock` | Restore stock on cancellation | Same catalog error mapping | None configured | Stock restoration after cancel verified (4→5) |
| Orders → Notifications | `POST /internal/v1/notifications` | Notify customer on order confirmed/cancelled/etc. | **Swallows all RuntimeExceptions**; logs warning only (`Notification delivery failed for user=… type=…: <ExceptionClass>`) — best-effort, no retry/outbox | None configured | Notification count increased during smoke; failures silent |
| Payment → Orders | `GET /internal/v1/orders/{id}`, `POST /internal/v1/orders/{id}/payment-confirmed` | Validate order ownership/status/amount; confirm payment and transition order | GET: 404 → `ORDER_NOT_FOUND`, non-404 → 502 `ORDER_SERVICE_ERROR`, access error → 503 `ORDER_SERVICE_UNAVAILABLE`; confirm: non-2xx → 502 `ORDER_CONFIRMATION_FAILED`, access error → 503 | None configured | Order transitioned to `CONFIRMED` on payment create verified |
| Operations → Inventory | `POST /internal/v1/inventory/acquired-devices` | Create inventory intake on acquisition `COMPLETED` | 409 → `INVENTORY_INTAKE_CONFLICT`, 400 → `INVENTORY_INTAKE_REJECTED`, other → 502 `INVENTORY_SERVICE_ERROR`, access error → 503 `INVENTORY_SERVICE_UNAVAILABLE` | None configured | Intake record created (`sourceType=CUSTOMER_ACQUISITION`) verified |
| Operations → Payments | `POST /internal/v1/selling-payments` | Record selling payout outcome when admin records payment | 400 → `PAYMENT_REJECTED`, other → 502 `PAYMENT_SERVICE_ERROR`, access error → 503 `PAYMENT_SERVICE_UNAVAILABLE` | None configured | Selling payment `RC-SPAY-…` created verified |
| Operations → Notifications | `POST /internal/v1/notifications` | Status/decision notifications to customer (when userId present) | **Swallows all RuntimeExceptions**; logs warning only, no retry | None configured | Notifications appeared during acquisition smoke; failures silent |
| Reporting → Identity | `GET /internal/v1/identity/stats` | Customers analytics | Per-section degradation: `RestClientResponseException` → `available=false` with status/error; `ResourceAccessException` → unavailable; returns section not exception | None configured | Service cannot start (blocked before any call) |
| Reporting → Catalog | `GET /internal/v1/catalog/stats` | Catalog analytics | Same per-section degradation | None configured | Blocked by startup failure |
| Reporting → Inventory | `GET /internal/v1/inventory/stats` | Inventory analytics | Same | None configured | Blocked |
| Reporting → Orders | `GET /internal/v1/orders/stats` | Orders analytics | Same | None configured | Blocked |
| Reporting → Payments | `GET /internal/v1/payments/stats` | Payments analytics | Same | None configured | Blocked |
| Reporting → Operations | `GET /internal/v1/selling-requests/stats` | Acquisitions analytics | Same | None configured | Blocked |
| Reporting → Support | `GET /internal/v1/support/stats`, `GET /internal/v1/notifications/stats` | Support and notifications analytics | Same | None configured | Blocked |
| Identity outbox → Kafka | Topic `revocart.identity.account-status.v1` | Account events | Outbox relay retries/backoff/replay; see Kafka audit | Poll/retry/claim configured | 7 rows PUBLISHED verified |
| Kafka → Identity consumer | Topic `revocart.workforce.staff.v1` | Staff offboarding | Retry x3 then DLT; no retry for malformed/unsupported | Retry/DLT configured | Consumer joined partition 0 |

**No communication found:** Identity does not call other services. Catalog does not call any service. Payments does not call Catalog/Notifications. Support does not call other services. Gateway does not make service-to-service internal calls. Eureka is used only for gateway service discovery (and service registration), not internal calls.

**Ports / Eureka names:**
| Service | Eureka app name | Port | Direct internal reachability |
|---|---|---:|---|
| identity | `revocart-identity-service` | 8081 | Yes (host-mapped; internal token required) |
| catalog | `revocart-catalog-search-service` | 8083 | Yes |
| inventory | `revocart-inventory-refurb-service` | 8084 | Yes |
| pricing | `revocart-pricing-checkout-service` | 8085 | Yes |
| orders | `revocart-order-fulfillment-service` | 8086 | Yes |
| payments | `revocart-payment-service` | 8087 | Yes |
| operations | `revocart-operations-service` | 8088 | Yes |
| support | `revocart-support-notification-service` | 8089 | Yes |
| reporting | `revocart-reporting-service` | 8090 | Failed startup |
| gateway | `revocart-gateway` | 8080 | Public entry |
| eureka | `revocart-eureka` | 8761 | Discovery dashboard |

---

## 4. Communication Diagram

```
                                  ┌──────────────┐
                                  │   Frontend   │
                                  └──────┬───────┘
                                         │ HTTPS/JSON (JWT)
                                         ▼
                          ┌────────────────────────────┐
                          │      revocart-gateway      │  :8080
                          │ JWT (JWKS), CORS, rate     │
                          │ limit, strip/inject headers│
                          │ deny /api/v1/internal/**   │
                          └──────┬──────────┬──────────┘
                                 │ lb:// (Eureka, 9 apps)  │
     ┌───────────┬───────────┬───┴────┬──────┬──────┬─────┴────┬───────────┬───────────┐
     ▼           ▼           ▼        ▼      ▼      ▼          ▼           ▼           ▼
 identity     catalog     inventory  pricing orders payments  operations   support   reporting
  :8081        :8083       :8084     :8085   :8086   :8087     :8088        :8089      :8090
                                                                                         ▲
                                                                                         │ FAILS STARTUP
                                                                                         │ (RestClient.Builder)

 Internal synchronous HTTP calls (direct URLs, X-Internal-Token, no timeouts/retries/CB):
   inventory ──► catalog (product/stock)
   pricing   ──► catalog (product/stock)
   pricing   ──► orders (create order)
   orders    ──► catalog (restore stock)
   orders    ──► notifications (best-effort, failures swallowed)
   payments  ──► orders (get/confirm payment)
   operations ──► inventory (acquisition intake)
   operations ──► payments (record selling payout)
   operations ──► notifications (best-effort, failures swallowed)
   reporting  ──► identity, catalog, inventory, orders, payments, operations, support (stats; blocked)

 Kafka (identity only; NOT business communication):
   identity outbox ──► revocart.identity.account-status.v1
   revocart.workforce.staff.v1 ──► identity consumer (group revocart-identity-service) ──► DLT
```

---

## 5. Internal Authentication & Token Validation

- **Header:** `X-Internal-Token` on every internal `/internal/v1/**` request.
- **Validation:** every internal controller compares provided token with configured `revocart.internal.token` using `MessageDigest.isEqual` (constant-time). Source inspected across identity, catalog, inventory, orders, payments, operations, support controllers.
- **Default:** a shared static local default value exists in code/config (overridable via `REVOCART_INTERNAL_TOKEN`); same token assumed by every caller and target.
- **Spring Security:** each service permits `/internal/**` at filter chain level and delegates auth to controller token check. Gateway denies `/api/v1/internal/**` and has no route for `/internal/**`.
- **Runtime tests:**
  - Valid token: 200 on tested internal endpoints (inventory, catalog, identity, orders, payments, operations, support).
  - Wrong/missing token: 403 `INTERNAL_TOKEN_INVALID` on all tested endpoints **except** identity `GET /internal/v1/identity/stats` returned **500 `INTERNAL_ERROR`** for missing, wrong token, and buyer bearer without token (controller throws `ResponseStatusException` which generic handler does not map to 403; no data returned).
  - Gateway `/api/v1/internal/**` unauthenticated → 401; with admin bearer → 403; raw `/internal/v1/identity/stats` via gateway → 404.
- **Observations:** constant-time comparison is good; shared static token and direct host port reachability are a major security weakness (see Security Audit H-01). No service-to-service identity, scoped tokens, rotation, mTLS, or audience restriction exists.

---

## 6. Failure Propagation & Resilience

### Configured behavior
- Gateway: connect timeout 3s, response timeout 15s; no retry filter; rate limit Redis with in-memory fallback; Eureka load balancing; **no circuit breaker**.
- Internal `RestClient`s: created via `RestClient.builder().baseUrl(...).defaultHeader(...)` only — **no request factory with connect/read timeouts configured, no retries, no circuit breaker, no bulkhead**.
- Domain clients map `ResourceAccessException` to 503 and `RestClientResponseException` to 404/409/400/502 depending on client/method (table above). Notification clients swallow all runtime exceptions.
- Reporting is coded to degrade per section (so one unavailable service does not fail overview), but the service fails at startup before any of this runs.
- Identity outbox protects Kafka publishing; no other outbox/resilience for internal HTTP side effects.

### Failure propagation scenarios
| Failure | Current behavior | Impact |
|---|---|---|
| Catalog down during checkout | Pricing `CatalogInternalClient` maps access error → 503 `CATALOG_SERVICE_UNAVAILABLE`; order not created | User sees 503; partial cart unchanged (no stock mutated if first call fails) |
| Orders down during checkout | Pricing stock may have been decremented via catalog before order creation fails; checkout compensation attempts stock restore on failure (code includes compensation) — if compensation also fails, stock drift possible | Inconsistent stock without outbox/saga |
| Catalog down during inventory approve/scrap | Inventory API returns 503/502; approve/scrap transition may fail/roll back depending on TX ordering | Admin operation fails cleanly or produces partial state if remote call committed before local rollback |
| Orders down during payment confirm | Payment row inserted `PROCESSING`, order confirm call fails → local payment marked `FAILED`, exception rethrown; if order service actually committed confirmation then failure occurred after remote commit, order may be `CONFIRMED` while payment `FAILED` | Cross-service inconsistency possible |
| Notifications down | Orders/operations notification clients swallow exception and log warning; business operation succeeds | Notifications silently lost, no retry |
| Payments down during acquisition payment record | Operations returns 502 `PAYMENT_SERVICE_ERROR`/503; acquisition transition likely rolls back or stays pending (no payment record) | Flow blocked until payment service recovers; retry manual |
| Inventory down during acquisition completion | Operations returns 502/503; transaction rolls back completion (documented design); intake may already exist if failure after remote commit but intake is idempotent by sellingRequestId | Flow can retry; remote call may have committed |
| Reporting downstream down | Per-section degradation intended (`available=false`); cannot run today due startup failure | No reporting until fixed |
| Service hung (no timeout) | Internal RestClient waits indefinitely (no read timeout configured); caller request threads and DB connections/transactions can be held (many calls inside `@Transactional`), cascading exhaustion | Availability risk (High) |
| Identity JWKS down | Services decode JWT via JWK-set URI; cached keys may expire; no fallback/local public key in other services | Auth failures possible if identity unavailable |
| Eureka down | Gateway `lb://` discovery may fail for new routing; internal calls unaffected (direct URLs) | Public traffic disrupted; internal direct calls continue |
| Gateway down | All public traffic stops; internal calls continue | Frontend unavailable |

### Transactions spanning network calls
Scan found many `@Transactional` service methods containing remote client calls, including:
- Inventory: `startRefurbishment`, `completeRefurbishment`, `approveForAvailability`, `scrapDevice` (catalog stock calls).
- Operations: `create`, `getOwn`/`acceptOffer`/`declineOffer`/`cancelOwn`, `updateStatusAdmin`, `updateNotesAdmin`, `addMessageAdmin`, `scheduleAdmin`, `startInspectionAdmin`, `completeInspectionAdmin`, `makeOfferAdmin`, `collectDeviceAdmin`, `initiatePaymentAdmin`, `recordPaymentAdmin`, appointment callbacks (notification/payment/inventory calls inside transactional service methods where used).
- Orders: `markPaymentConfirmedInternal`, `cancelOwn`, `adminUpdateStatus` (catalog/notification calls), plus read methods annotated read-only.
- Payments: `createPurchasePayment` (order calls).
- Pricing/Checkout: all cart/checkout methods including `placeOrder` (catalog/order calls).

This keeps DB transactions/locks open across network I/O and makes rollback unable to undo already-committed remote side effects; no distributed transaction/saga/outbox (except identity Kafka outbox) exists.

---

## 7. Tests & Verification Gaps

- Gateway tests: `GatewayRouteConfigurationTest` (exactly 9 service routes, discovery URIs, no partner procurement route), `GatewayApplicationTests` (security/role routing, buyer denied admin inventory, selling routes allowed, no partner headers/routes), `GatewayRateLimitFilterTest`, `GatewayErrorWebExceptionHandlerTest`, `RevocartJwtAuthenticationConverterTest`, `GatewayApplicationTests` — 16 tests pass.
- Identity internal stats token test? Identity API tests exist but runtime verified 500 bug not covered.
- No automated inter-service contract/integration tests exist outside identity; no Testcontainers multi-service test; no failure-mode/chaos tests; no tests asserting internal token 403 or client timeout behavior across services.
- Runtime smoke verified internal token 403 for inventory/catalog/orders/payments/operations/support and identity 500 defect; verified end-to-end REST workflows (detailed in `TESTING_AND_VERIFICATION.md`).

---

## 8. Findings & Recommendations

**Strengths:** clear ownership; gateway-only external ingress; defense-in-depth JWT validation in services; constant-time internal token checks; gateway denies `/api/v1/internal/**`; client error mapping present on most domain clients; best-effort notifications don't break primary flows; reporting designed for degradation; no cross-service DB calls.

**Recommendations (not applied):**
1. Configure explicit connect/read timeouts on every `RestClient` and consider retries only for idempotent calls; add circuit breakers/bulkheads.
2. Move remote calls outside local DB transactions or adopt outbox/saga orchestration for cross-service consistency; add compensation/idempotency for checkout stock/order and payment/order confirmation.
3. Replace shared static internal token with per-service auth (mTLS/OAuth client credentials/scoped signed tokens), remove committed default, restrict service ports to private network.
4. Make notification delivery durable (outbox/queue + retries) instead of swallowed best-effort.
5. Fix identity internal token handling to return 403, not 500.
6. Remove or implement gateway routes for missing controllers; align gateway route/security rules with actual API surface and add contract tests.
7. Add end-to-end tests across services and failure-path tests (catalog/orders/payments down).
