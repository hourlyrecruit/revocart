# 02 - API, Security & Integration Standards

**Document Status (verified against repository 2026-12-15):** Implemented backend **source baseline** for the finalized RevoCart model (M01, M03–M10 + Eureka/gateway) reconciled against the **expanded approved security, identity and API requirements**. Baseline is `PARTIALLY IMPLEMENTED` for expanded scope; gaps are `PLANNED`/`CONFIGURED ONLY`/`OPEN BUSINESS DECISION`.

**Execution status:** Static documentation verification only. No tests, builds, Testcontainers, or services were run for this pass; execution status is **`NOT VERIFIED`**. Prior audit runtime results are historical evidence and are labeled as such.

**Companion documents:** architecture overview and D/OD register in `01-architecture-overview-and-service-reconciliation.md`; requirement statuses in `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; data ownership in `03-data-events-and-distributed-workflows.md`; ERDs in `05-service-erds.md`; sequence diagrams in `06-critical-workflow-sequence-diagrams.md`; external/data flows in `07-data-flow-and-external-integrations.md`.

---

## 1. API Conventions

### 1.1 Implemented Baseline Conventions

| Concern | Implemented baseline (`IMPLEMENTED` unless noted) |
|---|---|
| Protocol / format | HTTPS expected in production; JSON (`application/json`); `multipart/form-data` only for acquisition attachment upload (operations) |
| Public/customer prefix | `/api/v1/...` |
| Admin prefix | `/api/v1/admin/...` (`ADMIN` role; finer identity permissions on selected endpoints) |
| Internal prefix | `/internal/v1/...` — not exposed through gateway; every internal controller must validate `X-Internal-Token` |
| Error body | JSON with timestamp, status, code, message, path, correlationId, and field errors where applicable (`ErrorResponse`); shaping differs by service and some framework errors escape the contract (see §1.3) |
| Correlation | `X-Correlation-Id` resolved/injected by gateway and propagated by services into MDC logging |
| Ownership | Derived from authenticated JWT `sub`; client-supplied user/customer IDs are not proof of ownership (auto-increment `X-User-Id` headers are stripped and re-injected by gateway, services re-authenticate JWT independently) |
| Identity propagation | Gateway strips `X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token` then re-injects verified JWT-derived values (`X-Staff-Id` only if JWT contains `staffId`; current identity tokens contain `isInternalStaff`/`tokenVersion`, not `staffId`) |
| Pagination | Query params `page`/`size` with `PageResponse` shape on list endpoints; bounds/validation vary per endpoint |
| API docs | Springdoc OpenAPI per service at `/v3/api-docs` and `/swagger-ui.html`; gateway local profile exposes service links |

### 1.2 Expanded Target API Standards (Approved Scope)

| Requirement | Status | Evidence / gap |
|---|---|---|
| Standard success/response envelope and uniform error contract | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` (OD-13) | Services return ad-hoc JSON maps/records; `ErrorResponse` exists but global exception handlers differ and framework errors return `500`; no validated contract test suite |
| Consistent `400` for malformed/missing parameters and `404` for unknown routes | `PARTIALLY IMPLEMENTED` | Prior audit evidence (not re-verified): malformed `page=abc`, missing required query params, missing internal path IDs and gateway-routed unimplemented paths returned downstream `500` |
| Idempotency keys for payment/checkout/order/acquisition mutations | `PARTIALLY IMPLEMENTED`; remaining contracts `OPEN BUSINESS DECISION` (OD-07, OD-13) | Shared `IdempotencyFilter` handles `Idempotency-Key` on mutating requests: keys over 120 characters return 400 `IDEMPOTENCY_KEY_TOO_LONG`; responses below 500 (2xx-4xx) are cached per key/path/user and replayed; 5xx responses are not cached so retries reach the handler. `POST /payments` stores `purchase_payments.idempotency_key` (max 120); a non-`FAILED` payment replays, and a retry after `FAILED` creates a new row with the same key (V4). Refunds store keys in `payment_refunds.idempotency_key`; inventory acquired-device intake is idempotent by unique `selling_request_id` |
| API versioning and backward compatibility policy | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` (OD-13) | Path uses `/api/v1`; no documented deprecation/versioning policy |
| OpenAPI contract accuracy | `PARTIALLY IMPLEMENTED` | Springdoc scans controllers; payment docs now describe COD/Razorpay verification, refunds, webhooks, audit and V3/V4 idempotency behavior |
| Acquisition photo uploads restricted to product photos only | `OPEN BUSINESS DECISION` (OD-02) | Approved scope is product photos only; current code accepts `IMAGE`/`DOCUMENT` attachment types and JPEG/PNG/WebP/PDF content types; local filesystem storage (`REVOCART_UPLOAD_DIR`) instead of private S3 |

### 1.3 Common Status Codes

- `200`/`201` success as returned by controllers.
- `400` validation/state errors (`INVALID_STATE_TRANSITION`, invalid payload, invalid payment method).
- `401` missing/invalid/expired JWT (`UNAUTHORIZED` gateway/security entry point).
- `403` authenticated but lacks role/permission; invalid/missing internal token on most internal controllers (`INTERNAL_TOKEN_INVALID`).
- `404` resource missing **or** hidden from a different owner/customer.
- `409` duplicates/conflicts (duplicate email/phone, duplicate supplier receipt reference, duplicate selling-request attachment storage, invalid order/payment transition).
- `429` rate limit exceeded at gateway/identity auth limiter (with `Retry-After` and rate-limit headers exposed by gateway CORS).

**Historical runtime deviations (prior audit, 2026-12-15; `NOT VERIFIED` in this pass):**
- Malformed query parameters (catalog `page=abc`), missing required query params (inventory availability `productIds`), and missing internal path IDs returned `500` instead of `400`.
- Gateway-routed unimplemented prefixes and webhook paths returned downstream `500` instead of `404`; payment Razorpay webhook now has a handler (`POST /api/v1/webhooks/payments/razorpay`), while other placeholder webhook prefixes remain unimplemented.
- Identity `GET /internal/v1/identity/stats` with missing/wrong token returned `500 INTERNAL_ERROR` instead of `403` (the controller throws `ResponseStatusException(FORBIDDEN)`; the identity global handler does not translate it to 403 as observed). No data was leaked.

---

## 2. Authentication & Identity Lifecycle (M01)

### 2.1 Implemented Flow (`IMPLEMENTED` baseline)

1. `POST /api/v1/auth/register` creates a `BUYER` account in `PENDING_VERIFICATION` (email or E.164 phone; password hashed with BCrypt; validation length `8–128` only).
2. `POST /api/v1/auth/otp/request` creates an `otp_challenges` row (channel `SMS` when phone present, else `EMAIL`; purpose `REGISTRATION`/`LOGIN`/`PASSWORD_RESET`; BCrypt-hashed OTP; TTL default 10m, max attempts 5). In `local` profile with `REVOCART_OTP_EXPOSE_CODE=true` the response may include `devCode`. Actual email/SMS delivery adapter is **not implemented** (`PLANNED`).
3. `POST /api/v1/auth/otp/verify` verifies OTP, activates a `PENDING_VERIFICATION` account, and returns access + refresh tokens.
4. `POST /api/v1/auth/login` validates credentials and `ACTIVE` status and returns access + refresh tokens.
5. `POST /api/v1/auth/token/refresh` hashes presented refresh token, rotates the session, and on reuse of a revoked token revokes the whole `family_id` and audits `REFRESH_TOKEN_REUSE_DETECTED`.
6. `POST /api/v1/auth/logout` requires authentication; can revoke the presented refresh token and/or all sessions for the user (`revokeAllSessions`). Already-issued access tokens remain accepted until expiry except where the identity service's `AccountStateTokenValidator` rejects changed `tokenVersion`/non-active status (other services/gateway validate signature/JWKS only; prior audit finding).
7. `GET /api/v1/auth/.well-known/jwks.json` publishes the RSA signing key set.
8. Access tokens are RS256 JWTs from identity with claims: `iss`, `sub` (user UUID), `roles`, `permissions`, `isInternalStaff`, `tokenVersion`, expiry (default 15m). Refresh TTL default 7d; `device_info` stored on session. If PEM keys are not configured, identity generates an ephemeral RSA keypair (`docs/development/JWT-KEY-MANAGEMENT.md`).

**No password reset endpoint exists** despite `PASSWORD_RESET` in `otp_challenges.purpose`; email/SMS password-reset delivery is `PLANNED`.

**Admin bootstrap:** no seeded admin and no public bootstrap endpoint. An operator invokes identity once with `--bootstrap-admin` and `REVOCART_BOOTSTRAP_ADMIN_EMAIL`, `REVOCART_BOOTSTRAP_ADMIN_PASSWORD`, `REVOCART_BOOTSTRAP_ADMIN_FULL_NAME`; the process exits after the attempt.

### 2.2 Approved Expanded Identity/Security Requirements vs Implementation

| Requirement | Status | Evidence / gap |
|---|---|---|
| Strict public roles `ADMIN`/`BUYER`; one `BUYER` account buys and sells | `IMPLEMENTED` | `PublicRole`, V8 constraint/migration; no seller/partner/agent roles |
| RS256 JWT, refresh rotation/reuse handling, JWKS, logout revocation | `PARTIALLY IMPLEMENTED` | Implemented as above; access-token revocation is not propagated to gateway/other services until TTL; ephemeral key fallback when PEM unset |
| Super Admin as an `ADMIN` privilege flag | `PLANNED` / `OPEN BUSINESS DECISION` (OD-04) | No flag/claim/column; only `is_internal_staff` and flat identity permissions exist |
| Granular permission groups with Redis caching | `PLANNED` / `OPEN BUSINESS DECISION` (OD-05) | Flat `permissions`/`role_permissions`/`user_permissions`; only identity admin endpoints check authority codes; no groups, no Redis permission cache; other services check `hasRole('ADMIN')` only |
| MFA/TOTP | `PLANNED` / `OPEN BUSINESS DECISION` (OD-06) | No MFA enrollment/challenge/secret/recovery columns or endpoints |
| Strong password policy/complexity/breach checks | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` (OD-06) | BCrypt hashing; `@Size(min=8,max=128)` only on registration/staff creation; no complexity/breach/password history |
| Failed-login lockout and account unlock path | `PLANNED` / `OPEN BUSINESS DECISION` (OD-06) | No lockout counters/columns; fixed-window auth rate limiting (Redis with local fallback) exists but is not account lockout |
| Permanent/tamper-evident audit logs | `PARTIALLY IMPLEMENTED` | `identity_audit_logs` is append-only via DB trigger (`V4`); other services keep domain audit rows without DB-enforced immutability; no unified audit store/export |
| Email/SMS/OTP delivery and templates | `PLANNED` | Only DB OTP challenge + local `devCode`; no provider adapters/templates/logs/retries |

### 2.3 Identity Flow Diagram (Current Implementation + Gaps)

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant GW as revocart-gateway :8080
    participant ID as M01 Identity :8081
    participant DB as revocart_identity
    participant Redis as Redis :6379
    participant Kafka as Kafka :9092

    Client->>GW: POST /api/v1/auth/register
    GW->>ID: route /api/v1/auth/**
    ID->>DB: insert user_accounts (PENDING_VERIFICATION) + BUYER role
    ID-->>Client: registration response

    Client->>GW: POST /api/v1/auth/otp/request
    GW->>ID: route
    ID->>Redis: fixed-window auth rate-limit check (local fallback)
    ID->>DB: insert otp_challenges (EMAIL or SMS)
    Note over ID: IMPLEMENTED: DB OTP hash + local devCode; PLANNED: email/SMS provider delivery
    ID-->>Client: OTP response (+ devCode only in local profile when enabled)

    Client->>GW: POST /api/v1/auth/otp/verify
    GW->>ID: route
    ID->>DB: validate OTP, activate account, issue refresh_sessions family
    ID-->>Client: RS256 access JWT + opaque refresh token

    Client->>GW: POST /api/v1/auth/login
    GW->>ID: route
    ID->>DB: BCrypt password check, ACTIVE status check
    ID->>DB: insert refresh session / audit LOGIN_FAILED or success
    ID-->>Client: access JWT + refresh token

    Client->>GW: POST /api/v1/auth/token/refresh
    GW->>ID: route
    ID->>DB: lookup token_hash; rotate session; reuse => revoke family
    ID-->>Client: new access + refresh token

    Client->>GW: POST /api/v1/auth/logout (Bearer)
    GW->>ID: route authenticated
    ID->>DB: revoke refresh session(s)
    Note over GW,ID: Access token remains valid until 15m TTL except identity DB tokenVersion check

    Client->>GW: GET /api/v1/auth/.well-known/jwks.json
    GW->>ID: public route
    ID-->>Client: RSA JWK set

    Note over ID,Kafka: IMPLEMENTED (identity only): transactional outbox + staff-offboarded consumer/DLT/replay
```

### 2.4 Identity Outbox/Kafka (Implemented, Identity Only)

- Tables: `outbox_events` (V2 + V6 retry columns `next_retry_at`, `last_error`, `failed_at`), `processed_events`, `outbox_replay_audit` (V7).
- Relay scheduler claims pending events, publishes with retry/backoff/jitter and max attempts; failed events are inspectable/replayable by ADMIN permission holders; Kafka consumer (`StaffOffboardedConsumer`) idempotent via `processed_events`, retries/DLT topic configurable.
- Documentation in protected `docs/development/KAFKA-OUTBOX-RETRY.md`, `KAFKA-OUTBOX-RECOVERY.md`, `KAFKA-CONSUMER-RELIABILITY.md` (unchanged). Other 8 services declare Kafka starter/config but have no business producers/consumers (`CONFIGURED ONLY`).

---

## 3. Role & Permission Model

### 3.1 Public Roles (`IMPLEMENTED`)

Only `ADMIN` and `BUYER` exist in `PublicRole` and in identity DB after V8 (`chk_role_code CHECK (code IN ('ADMIN','BUYER'))`). `SELLER`, `PARTNER`, `AGENT` are not valid roles. Historical V1/V3/V5 seed legacy permission rows/`PARTNER` references remain for Flyway immutability; V8 migrates any `PARTNER` assignments to `BUYER` and removes the role.

| Endpoint area | Anonymous | `BUYER` | `ADMIN` |
|---|---|---|---|
| `/api/v1/auth/**` (except logout), JWKS | Allowed | Allowed | Allowed |
| `/api/v1/auth/logout` | Denied | Allowed (own session) | Allowed (own session) |
| `/api/v1/users/me` | Denied | Allowed (own profile) | Allowed (own profile) |
| `GET /api/v1/products/**`, categories, brands | Allowed | Allowed | Allowed |
| `GET /api/v1/stores/**`, `/api/v1/inventory/availability/**` | Allowed | Allowed | Allowed |
| `/api/v1/carts/**`, `/api/v1/checkout/**` | Denied | Allowed (own) | Denied by `@PreAuthorize("hasRole('BUYER')")` |
| `/api/v1/orders/**`, `/api/v1/payments/**`, `/api/v1/selling-payments/**` | Denied | Own data only | Denied on buyer-only controllers (`BUYER` method guard); purchase payment admin list only on `/api/v1/admin/payments` |
| `/api/v1/selling-requests/**` | Denied | Allowed, own requests only | Denied by `@PreAuthorize("hasRole('BUYER')")` (use admin endpoints) |
| `/api/v1/support/tickets/**` | Denied | Own tickets only | Denied (use admin support) |
| `/api/v1/notifications/**` | Denied | Own notifications (current code; approved exclusion conflict OD-03) | Own notifications (`hasAnyRole('BUYER','ADMIN')`, recipient ownership) |
| `/api/v1/admin/inventory/**` | Denied | 403 | Allowed (`ROLE_ADMIN`) |
| `/api/v1/admin/selling-requests/**`, `/api/v1/admin/appointments/**`, `/api/v1/admin/stores/**` | Denied | 403 | Allowed |
| `/api/v1/admin/products/**`, `/api/v1/admin/customers/**`, `/api/v1/admin/orders/**`, `/api/v1/admin/payments/**`, `/api/v1/admin/support/**`, `/api/v1/admin/analytics/**`, `/api/v1/admin/reports/**`, `/api/v1/admin/roles/**`, `/api/v1/admin/outbox-events/**` | Denied | 403 | Allowed (identity endpoints additionally require permission authority; see §3.2) |
| `/internal/v1/**` | Requires valid `X-Internal-Token` at controller; filter permits `/internal/**` | No token -> 403 (identity stats: prior audit 500) | Same |
| `/api/v1/internal/**` via gateway | Denied (gateway `denyAll`) | Denied | Denied |

### 3.2 Fine-Grained Permissions (`PARTIALLY IMPLEMENTED`)

Identity admin endpoints require seeded identity permission authorities: `IDENTITY_STAFF_CREATE`, `IDENTITY_PERM_MANAGE`, `IDENTITY_USER_STATUS`, `IDENTITY_ROLE_PERM_READ`, `IDENTITY_ROLE_PERM_MANAGE`, `IDENTITY_OUTBOX_READ`, `IDENTITY_OUTBOX_REPLAY`. ADMIN receives these via V5/V7. `user_permissions`/`role_permissions` store flat codes and JWT includes `permissions`, but:

- Other services enforce `hasRole('ADMIN')`/`hasRole('BUYER')` only; they do not check permission codes.
- There is no permission-group model, no Redis permission cache, and no token refresh/invalidation flow beyond `token_version` validation in identity.
- `AdminCustomerController` uses `hasRole('ADMIN')` only, not a permission code.
- Legacy permission seeds for retired modules (M02 partner/procurement, repairs/workforce, analytics) remain in historical V3 migration.
- Status: expanded group/caching/cross-service enforcement is `PLANNED`; semantics are `OPEN BUSINESS DECISION` (OD-05).

### 3.3 Ownership Rules (`IMPLEMENTED` baseline)

- Selling requests: `getOwn`, offer accept/decline, cancel, attachment upload/download load the request and compare `row.customerId` to JWT subject; mismatch returns not-found. Admin endpoints use `/api/v1/admin/selling-requests/**`.
- Orders: `loadOrder(orderId, ownerFilter)` checks `order.userId`; cross-customer returns 404.
- Purchase payments: detail/list filtered by authenticated user; selling payments listed by authenticated customer ID; internal selling-payment query by request validated with internal token.
- Notifications: read/read-all constrained to recipient; cross-user read returns 404.
- Support tickets: owner-filtered for buyer; admin endpoints require ADMIN; internal ticket notes (`internal=true`) hidden from customer view (service behavior).
- Downloads: authenticate and authorize owner/ADMIN before streaming from local upload storage.

### 3.4 Security Gap Register

| ID | Gap / Conflict | Status | Reference |
|---|---|---|---|
| SEC-01 | Super Admin privilege flag not implemented | `PLANNED` / `OPEN BUSINESS DECISION` | OD-04 |
| SEC-02 | Permission groups + Redis permission cache + cross-service authorization not implemented | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` | OD-05 |
| SEC-03 | MFA/TOTP, complexity policy, lockout/unlock absent | `PLANNED` / `OPEN BUSINESS DECISION` | OD-06 |
| SEC-04 | Access tokens not revoked gateway-wide after logout; other services only check JWT signature/issuer | `PARTIALLY IMPLEMENTED` | `01`, `04`, audit SECURITY_AUDIT |
| SEC-05 | Ephemeral RSA keys generated when PEM env not set; production key management/rotation unspecified | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` | protected `docs/development/JWT-KEY-MANAGEMENT.md`, OD-12/13 |
| SEC-06 | Static shared `X-Internal-Token` for service-to-service auth; no rotation/mTLS/workload identity | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION` | D-05, OD-05 |
| SEC-07 | Internal `/internal/**` permitAll at filter layer; relies on controller token check; prior audit identity stats returns 500 on bad token | `PARTIALLY IMPLEMENTED` | §5, `04` |
| SEC-08 | Acquisition uploads: `DOCUMENT`/PDF accepted and local filesystem used vs approved product-photos-only/private S3 | `OPEN BUSINESS DECISION` | D-01, OD-02 |
| SEC-09 | Buyer notification inbox/read-unread exists though approved exclusion says no inbox | `OPEN BUSINESS DECISION` | D-03, OD-03 |
| SEC-10 | Audit immutability enforced only on `identity_audit_logs`; other audit tables not DB-protected | `PARTIALLY IMPLEMENTED` | `03`, OD-13 |

---

## 4. Gateway Security & Routing (`revocart-gateway`)

- **JWT validation:** reactive resource server validates JWTs via identity JWKS (`REVOCART_JWT_PUBLIC_KEY_JWK_URI` default `http://localhost:8081/api/v1/auth/.well-known/jwks.json`). Lazy JWKS resolution avoids blocking gateway startup before identity is online. Gateway does not perform account-status/`tokenVersion` DB validation; identity service does when directly validating tokens it receives.
- **Public exchange rules:** CORS preflight; actuator health/info; swagger; `/api/v1/auth/logout` authenticated; `/api/v1/auth/**` public; GET `/api/v1/categories/**`, `/api/v1/brands/**`, `/api/v1/products/**`, `/api/v1/search/**`, `/api/v1/pricing/products/**`, `/api/v1/stores/**`, `/api/v1/inventory/availability/**`; `/api/v1/webhooks/**` permitted. Payment webhooks now have a handler: `POST /api/v1/webhooks/payments/razorpay` verifies `X-Razorpay-Signature` and de-duplicates by `(provider, event_id)`. Other permitted placeholder prefixes (for example fulfillment/notifications webhooks and repairs/workforce) had no handlers in the prior audit and returned downstream `500` rather than `404` (historical).
- **Internal guard:** `/api/v1/internal/**` -> `denyAll`; gateway routes do not include `/internal/**`, so direct service ports remain reachable only on local network topology.
- **Admin guard:** `/api/v1/admin/**` -> `hasRole('ADMIN')`.
- **Buyer/operations group:** `/api/v1/selling-requests/**`, `/api/v1/selling-payments/**`, `/api/v1/carts/**`, `/api/v1/checkout/**`, `/api/v1/orders/**`, `/api/v1/payments/**`, `/api/v1/notifications/**`, `/api/v1/support/**` -> `hasAnyRole('ADMIN','BUYER')` at gateway with stricter `@PreAuthorize` downstream.
- **Other exchanges:** must be authenticated.
- **Identity header handling:** `IdentityContextGlobalFilter` removes configured client-supplied headers (`X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token`) on every request, injects/resolves `X-Correlation-Id`, and for authenticated JWT sets verified `X-User-Id`, `X-User-Roles`, `X-User-Permissions`, optionally `X-Staff-Id` if the claim exists. Partner header propagation/security was removed.
- **Gateway routes (all `lb://` discovery URIs):**
  - identity: `/api/v1/auth/**`, `/api/v1/users/**`, `/api/v1/admin/staff-users/**`, `/api/v1/admin/users/**`, `/api/v1/admin/customers/**`, `/api/v1/admin/roles/**`, `/api/v1/admin/outbox-events/**`
  - catalog-search: `/api/v1/categories/**`, `/api/v1/brands/**`, `/api/v1/products/**`, `/api/v1/search/**`, `/api/v1/admin/products/**`, `/api/v1/admin/search/**`
  - inventory-refurb: `/api/v1/inventory/**`, `/api/v1/admin/inventory/**`
  - pricing-checkout: `/api/v1/pricing/**`, `/api/v1/carts/**`, `/api/v1/checkout/**`, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**`
  - order-fulfillment: `/api/v1/orders/**`, `/api/v1/admin/orders/**`, `/api/v1/webhooks/fulfillment/**`
  - payment: `/api/v1/payments/**`, `/api/v1/selling-payments/**`, `/api/v1/admin/payments/**`, `/api/v1/webhooks/payments/**`
  - operations: `/api/v1/stores/**`, `/api/v1/repairs/**`, `/api/v1/selling-requests/**`, `/api/v1/admin/selling-requests/**`, `/api/v1/admin/stores/**`, `/api/v1/admin/appointments/**`, `/api/v1/admin/workforce/**`
  - support-notification: `/api/v1/support/**`, `/api/v1/admin/support/**`, `/api/v1/notifications/**`, `/api/v1/webhooks/notifications/**`
  - reporting: `/api/v1/admin/analytics/**`, `/api/v1/admin/reports/**`
  - Several route predicates have no controller implementation (search/admin search, pricing/admin pricing/admin promotions, repairs, admin workforce, webhooks); these are `CONFIGURED ONLY` placeholders.
- **Rate limiting:** Redis-backed fixed-window filter with local fallback; default 120/min; sensitive policies auth-login 10/min, auth-otp 5/min, checkout 20/min, payments 20/min (`application.yml`). Identity service also has its own auth rate limiter (Redis with local fallback, default 10/min) on sensitive auth endpoints.
- **CORS:** localhost origin patterns configured; credentials allowed; correlation/rate-limit headers exposed (`http://localhost:*` default).
- **Retired M02:** old partner-procurement route, stub route, security rule, and properties were removed.

---

## 5. Internal Service Integration Contract

### 5.1 Token Contract (`PARTIALLY IMPLEMENTED`)

- All internal endpoints live under `/internal/v1/**`; the gateway has no route for them and denies `/api/v1/internal/**`.
- Controllers validate `X-Internal-Token` via constant-time `MessageDigest.isEqual` against `${revocart.internal.token:revocart-local-internal-token}` (override `REVOCART_INTERNAL_TOKEN`). Prior audit: missing/invalid token returned 403 on catalog/inventory/orders/payments/operations/support, but `500` on identity `/internal/v1/identity/stats`.
- Service-to-service clients use Spring `RestClient` with base URL properties (`revocart.services.*`) and send `X-Internal-Token`. No configured timeouts/retries/circuit breakers; several calls occur inside transactions (see `03`, `07`).
- Shared static token is a local-development mechanism; stronger auth (rotation/mTLS/workload identity) is `OPEN BUSINESS DECISION` (D-05/OD-05).

### 5.2 Implemented Internal Endpoints

| Owner | Internal endpoints |
|---|---|
| M01 Identity | `GET /internal/v1/identity/stats` |
| M03 Catalog | `GET /internal/v1/catalog/stats`; `GET /internal/v1/catalog/products/{id}` |
| M04 Inventory | `GET /internal/v1/inventory/stats`; `GET /internal/v1/inventory/availability/{catalogProductId}?storeId=`; `GET /internal/v1/inventory/stock`; `POST /internal/v1/inventory/reservations`; `GET /internal/v1/inventory/reservations/{reference}`; `POST /internal/v1/inventory/reservations/{reference}/commit`; `POST /internal/v1/inventory/reservations/{reference}/release`; `POST /internal/v1/inventory/acquired-devices`; `GET /internal/v1/inventory/acquired-devices/{sellingRequestId}` |
| M06 Orders | `POST /internal/v1/orders` (order creation for checkout with reservation reference); `GET /internal/v1/orders/{id}`; `POST /internal/v1/orders/{id}/payment-confirmed`; `GET /internal/v1/orders/stats` |
| M07 Payments | `GET /internal/v1/payments/stats`; `POST /internal/v1/selling-payments`; `GET /internal/v1/selling-payments`; `POST /internal/v1/payments/refunds` |
| M08 Operations | `GET /internal/v1/selling-requests/stats`; `GET /internal/v1/selling-requests/{id}`; `POST /internal/v1/appointments`; `GET /internal/v1/appointments/by-request/{sellingRequestId}`; `GET /internal/v1/appointments/stats`; `GET /internal/v1/stores/{id}`; `GET /internal/v1/stores/{id}/slots` |
| M09 Support/Notification | `POST /internal/v1/notifications`; `GET /internal/v1/support/stats`; `GET /internal/v1/notifications/stats` |
| M05 Pricing/Checkout | No inbound internal endpoints; calls catalog/inventory/orders internal clients |
| M10 Reporting | No inbound internal endpoints; calls all owning-service stats endpoints |

### 5.3 Protected Uploads (`PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION`)

- Acquisition attachments: buyer ownership (`BUYER`) on `/api/v1/selling-requests/{id}/attachments` or `ADMIN` on `/api/v1/admin/selling-requests/{id}/attachments`; download requires owner/ADMIN.
- Files stored on local filesystem at `${REVOCART_UPLOAD_DIR:./data/uploads/acquisition}` with random storage names; metadata in `selling_request_attachments` (`attachment_type`, filename, content type/size, storage key, uploader). Multipart limits `10MB` file / `25MB` request in operations config; service enforces 10MB and allowed content types `image/jpeg`, `image/png`, `image/webp`, `application/pdf`.
- **Approved expanded scope conflict:** requirements specify **product photos only** and private S3-compatible storage. Current code additionally accepts `DOCUMENT` attachment type/PDF and uses local filesystem; MinIO properties exist in catalog, inventory, orders, operations, support and reporting YAML but MinIO SDK is not declared in POMs. Conflict is `OPEN BUSINESS DECISION` (D-01/OD-02); no behavior was changed. Antivirus/content scanning, retention, and object storage provider remain undecided.

---

## 6. Deviations, Conflicts & Open Business Decisions

All items below are documented only; no source behavior was changed by this documentation pass. Master IDs are in `01-architecture-overview-and-service-reconciliation.md` §6–§7 and detailed requirement mapping is in `docs/traceability/REQUIREMENTS_TRACEABILITY.md`.

| ID | Decision conflict / gap | Required decision |
|---|---|---|
| D-01 / OD-02 | Product-photos-only + private S3 vs current `IMAGE`/`DOCUMENT` + local filesystem | Decide enforcement (reject non-image/PDF? migrate existing docs?), S3 provider/SDK, encryption/access URLs, scanning, retention. |
| D-03 / OD-03 | Buyer notification inbox/read-unread implemented though approved exclusion says no buyer inbox | Decide remove/deprecate endpoints/columns or approve exception; align in-app vs email/SMS scope. |
| D-05 | Shared static internal token | Decide production service-to-service auth, rotation, network exposure. |
| OD-01 | Online offer/accept/decline conflict in acquisition | Decide removal/disable vs exception; handle existing offer columns/statuses. |
| OD-04 | Super Admin privilege flag | Define representation, grant/bootstrap, relation to identity permissions. |
| OD-05 | Permission groups/caching/cross-service permissions | Define model, Redis key/TTL/invalidation, cross-service enforcement, legacy seeds. |
| OD-06 | MFA/password/lockout | Define MFA coverage/recovery, password complexity/breach, lockout thresholds/unlock. |
| OD-07 | Payment gateway/webhooks/refunds/COD | COD, Razorpay verification/webhooks, refunds, reconciliation, immutable audit and payment/refund idempotency are implemented in source. Remaining decisions: production Razorpay credentials/merchant flow, automatic refunds on paid-order cancellation, settlement/reconciliation policy, COD eligibility/limits, payout provider/KYC/tax. |
| OD-13 | API contracts, testing/CI/observability | Decide success envelope/error contract/validation/idempotency; Failsafe cross-service tests; CI/branch protection/format; observability stack. |
