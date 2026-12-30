# RevoCart Backend Feature Gap Analysis

Version: 1.0 (2026-12-30)
Scope: gaps found by static source inspection. No runtime tests were executed for this analysis.

## 0. Summary

- Modules inspected: 10 (9 business services + gateway/shared infrastructure; Eureka included in M10).
- Features identified: 137.
- Implemented: 115. Partially implemented: 4. Not implemented: 16. Not verified: 3.
- Public frontend-facing endpoints: 316. Internal/service/provider endpoints: 42.
- Main risks for frontend work: missing seller/review/KYC modules, missing notification inbox, gateway access mismatch for homepage/recommendations/policies/GST config, incomplete offer workflow, placeholder routes, and partial entitlement automation.

Priority legend: P1 = blocks a core frontend flow, P2 = blocks an admin or secondary flow, P3 = enhancement or consistency issue.

## 1. Missing backend functionality

### G-01 Seller / marketplace partner module — P1
- Missing: seller registration/application, KYC, seller dashboard, listings, offers, seller-side fulfillment. No seller role exists.
- Evidence: frontend guide section 7 lists missing calls; no controller for listings/offers/KYC/seller applications.
- Impact: "Become a seller" and marketplace flows cannot be built.
- Backend work: define seller role/permissions or keep sellers offline; if online, add controllers, DTOs, tables, approval workflow and tests.

### G-02 Product reviews and ratings — P1
- Missing: review list/create/update, eligibility checks, admin moderation. No controller exists.
- Impact: product detail review section cannot load/post.
- Backend work: add review entity/table, endpoints, moderation status, eligibility based on delivered order.

### G-03 Guest checkout — P1
- Missing: guest cart and guest order creation. Cart and checkout require `ROLE_BUYER`.
- Impact: anonymous purchase flow not possible.
- Backend work: guest token/session cart, guest checkout order with contact email/phone, merge into buyer cart after login.

### G-04 Buyer notification inbox — P1
- Missing: `GET /notifications` message list, unread count, mark-as-read. Migration V4 dropped read columns. Only preferences exist.
- Impact: notification bell cannot show messages.
- Backend work: add notification message entity/table, list/read/mark-read endpoints, populate from dispatch.

### G-05 Push / real-time notifications — P2
- Missing: WebSocket/SSE/push endpoints. Channels are EMAIL, SMS, IN_APP only at template level.
- Impact: no real-time UI updates.
- Backend work: choose delivery mechanism and add endpoint/subscription model if needed.

### G-06 Admin category management — P2
- Missing: create/update/delete categories. Categories are read-only facets.
- Impact: admin cannot manage category catalog.
- Backend work: category CRUD endpoints, validation, uniqueness, usage checks.

### G-07 Admin brand management — P2
- Missing: create/update/delete brands.
- Impact: admin cannot manage brands.
- Backend work: brand CRUD endpoints.

### G-08 Product delete/archive/publish — P2
- Missing: dedicated delete/archive/publish endpoints. Only full product update exists.
- Impact: admin lifecycle actions must rely on `PUT /admin/products/{id}` status field, if supported by DTO.
- Backend work: add explicit lifecycle endpoints and status rules.

### G-09 Admin workforce module — P2
- Missing: `/admin/workforce/**` controller. Gateway route exists but no handler.
- Impact: calls return 404.
- Backend work: remove route or implement workforce (scheduling/assignment) endpoints.

### G-10 Admin search index operations — P2
- Missing: `/admin/search/**` controller. Gateway route exists but no handler.
- Impact: search admin operations unavailable.
- Backend work: remove route or implement reindex/synonym endpoints.

### G-11 Automated courier provider integration — P2
- Missing: provider API calls for booking, labels, live polling. Courier fields store API base URL/config ref only. Tracking is manual or provider webhook push.
- Impact: no live courier status sync beyond manual/webhook.
- Backend work: implement provider adapters and status mapping, or document manual process.

### G-12 Scheduled report generation and email delivery — P3
- Missing: scheduler/delivery for automatic reports. Reports are on-demand only.
- Impact: no scheduled exports.
- Backend work: add scheduler and delivery if required.

### G-13 Warranty entitlement auto-creation — P2
- Missing: public/admin endpoint to create entitlements. Only `POST /internal/v1/warranty/entitlements` exists. No inspected call site creates entitlements on order delivery.
- Impact: frontend cannot create entitlements; claims may fail without entitlements.
- Backend work: call internal endpoint when an order is delivered, or add admin endpoint and document process.

### G-14 Online offer workflow for selling requests — P2
- Missing: endpoints to create, view, accept or decline offers. Statuses `OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED` exist, but generic admin status endpoint rejects them.
- Impact: offer UI cannot function; status exists but no path.
- Backend work: add offer endpoints and buyer decision endpoints, or remove offer statuses from API docs.

### G-15 Fulfillment carrier webhook — P3
- Missing: `/webhooks/fulfillment/**` handler. Gateway route exists but no controller. Shipping provider webhook exists under `/webhooks/shipping/{providerCode}`.
- Impact: carrier push for order fulfillment not supported.
- Backend work: remove route or implement handler.

### G-16 Buyer address book — P3
- Missing: saved address CRUD. Address is sent with checkout only.
- Impact: checkout requires re-entering address each time.
- Backend work: add address entity/endpoints if required.

### G-17 Multi-gateway payment support — P3
- Missing: only Razorpay is integrated. No Paytm/Stripe/PayU.
- Impact: only Razorpay online payments and COD available.
- Backend work: add adapters if more gateways needed.

## 2. Partially implemented features

### G-18 Public access mismatch at gateway — P1
- Partial: gateway public GET list includes `/pricing/products/**` (no handler) and excludes `/homepage/**`, `/recommendations/**`, `/return-policies/**` effective, `/warranty/policies/effective`, `/pricing/gst-configuration`, `/media/**` listing.
- Source: `GatewaySecurityConfig` public path matchers and `application.yml` routes.
- Impact: frontend must send tokens for homepage/recommendations/policies/GST config; anonymous browsing of these sections fails.
- Backend work: decide intended public access; update gateway security and frontend accordingly; document final rule.

### G-19 Marketplace quick actions — P2
- Partial: `/admin/marketplace/**` requires only `ROLE_ADMIN` (no permission code) and includes `/offers/{id}` with no offer workflow.
- Impact: inconsistent authorization and unclear action behavior.
- Backend work: add permission codes or document admin-only behavior; remove or implement offer action.

### G-20 Homepage content access — P2
- Partial: public homepage endpoints exist but gateway requires token. Either make them public or keep authenticated and update frontend.
- Backend work: align gateway public paths with intended anonymous homepage.

### G-21 OTP delivery verification — P2
- Partial: OTP generation/verification implemented; actual email/SMS provider delivery not inspected or tested. `devCode` only returned when `REVOCART_OTP_EXPOSE_CODE=true` (not set in local compose).
- Impact: registration/login may fail in environments without delivery provider.
- Backend work: verify provider configuration and add delivery status/logging; expose dev code only in dev.

### G-22 Selling request offer statuses — P2
- Partial: offer statuses exist but no API workflow. See G-14.

## 3. Missing validation or error handling

### G-23 Checkout idempotency is optional
- `Idempotency-Key` is optional for `POST /checkout/orders` and `POST /payments`. Without it, retries can create duplicate orders/payments.
- Backend work: make header required or document mandatory frontend use (already recommended).

### G-24 Inconsistent Bean Validation coverage
- Some DTOs use `@NotNull/@NotBlank/@Size` etc.; others (`No*`) rely on service checks returning `VALIDATION_FAILED`. Frontend cannot rely on field-level 400 `fieldErrors` for all forms.
- Backend work: add Bean Validation to all request DTOs or document which forms return only top-level errors.

### G-25 Missing input validation examples
- Several admin DTOs are validated only in service code (for example `PurchaseOrderRequest`, `SupplierRequest`, `CourierRegionRequest`). Frontend must handle generic `VALIDATION_FAILED` and `INVALID_*` codes.
- Backend work: standardize validation and error codes; return field names where possible.

### G-26 Permission checks differ by endpoint
- Some admin endpoints use permission codes; `/admin/marketplace/**` uses only `ROLE_ADMIN`. Staff with limited admin role may see 403 on some actions and 200 on others.
- Backend work: apply consistent permission model or document exceptions.

### G-27 Missing ownership checks in some staff flows
- Controllers inspected do not limit staff users to assigned stores/repairs. A staff user with permission can act on any record.
- Backend work: add scope filters if business requires assignment-based access.

### G-28 Missing rate limits for some sensitive endpoints
- Rate limits exist only for default, login, OTP, checkout, payments. Admin write endpoints and support endpoints are not separately limited.
- Backend work: add limits for admin writes/support if needed.

## 4. Inconsistent API responses

### G-29 Mixed pagination shapes
- Most lists return `{ content, page, size, totalElements, totalPages, first, last }`. Outbox returns Spring Data `Page` with extra fields. Returns/warranty/media/purchase orders/invoices use map responses with `content` and paging.
- Impact: frontend needs different mappers per endpoint.
- Backend work: standardize page shape or document each.

### G-30 Admin media upload uses multipart while product media uses JSON record
- `POST /admin/media` is multipart file upload; `POST /admin/products/{id}/media` stores a JSON media record. Frontend must use two steps for product media.
- Backend work: document flow; optionally add direct product media upload.

### G-31 Offer flags in selling request detail without workflow
- `CustomerDetail` includes offer flags, but no offer endpoints exist. Frontend may show offer UI that cannot act.
- Backend work: remove offer fields from public response or implement offer workflow.

### G-32 Status enums not consistently returned as arrays
- Some endpoints return status via string fields; no endpoint lists allowed values. Frontend must hardcode enums from docs.
- Backend work: provide metadata endpoints or document enums (done in module doc).

### G-33 Error response gateway vs service differences
- Gateway errors for 401/403 may not include all fields (`fieldErrors`, `correlationId`) in the same way as service errors.
- Backend work: standardize gateway error writer output.

### G-34 Product price source vs pricing service
- Product price is stored in catalog and used by pricing/checkout. No separate price history or price management endpoint beyond product update.
- Backend work: document price ownership; add price history if needed.

## 5. Backend work required before frontend integration

1. Confirm intended public access for homepage, recommendations, effective policies and GST config; update gateway security (G-18, G-20).
2. Implement or remove placeholder gateway routes: workforce, admin search, fulfillment webhook, notifications webhook, pricing products (G-09, G-10, G-15).
3. Decide and implement seller strategy or remove seller-facing frontend expectations (G-01).
4. Add review/rating module if product detail needs reviews (G-02).
5. Add notification inbox or adjust frontend expectations (G-04).
6. Add warranty entitlement automation or admin endpoint (G-13).
7. Implement offer workflow or remove offer statuses/flags (G-14, G-31).
8. Standardize pagination and error shapes (G-29, G-33).
9. Add Bean Validation to all DTOs or document validation behavior (G-23, G-24, G-25).
10. Add category/brand/product lifecycle admin endpoints if admin catalog management is required (G-06, G-07, G-08).
11. Verify OTP and notification provider delivery in target environments (G-21, notification delivery).
12. Verify Razorpay live integration per payment method (G-17/verify flow) before release.
13. Add guest checkout if anonymous purchase is required (G-03).
14. Add automated courier integration or document manual tracking (G-11).
15. Add scheduled reports if required (G-12).

## 6. Frontend implementation notes derived from gaps

- Hide seller, review, KYC, guest checkout, notification inbox, push, admin category/brand, product delete, workforce, search index, courier automation, scheduled reports, entitlement creation, offer actions, address book, multi-gateway features until backend supports them.
- Treat homepage, recommendations, effective policies and GST config as authenticated (send token) unless gateway changes.
- Do not call placeholder routes.
- Use backend status enums exactly as documented; do not invent offer actions.
- Use backend error `message` for all `No*` DTO validation cases.
- Build notification UI around preferences only.
- Build selling request UI without offer accept/decline buttons.

## 7. Verification limits

- This analysis is based on static source inspection. No API calls, unit tests or integration tests were run for this document set.
- Earlier live checks in the project confirmed gateway JWKS, admin login, `/users/me`, and `/admin/customers` only. Those checks do not cover the gaps listed here.
- Runtime behavior, external provider integration and data migration state were not verified.
