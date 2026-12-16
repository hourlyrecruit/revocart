# RevoCart Security Audit

**Audit date:** 2026-12-15
**Scope:** Authentication/OTP/JWT/refresh/logout/JWKS/admin bootstrap; role, permission, ownership, internal and gateway checks; hardcoded secrets; CORS/CSRF; SQL injection; input validation; uploads; IMEI/PII; webhook signatures; internal auth; logging; rate limiting/brute-force controls; authorization negative testing via runtime smoke.

**Severity scale:** `CRITICAL` / `HIGH` / `MEDIUM` / `LOW` / `INFORMATIONAL`.

**Important:** This audit did not attempt exploitation beyond authorized runtime smoke checks with local test accounts in isolated smoke databases. No secrets, passwords, keys, or tokens are reproduced in this document. No security code or configuration was changed.

---

## 1. Findings Summary

| Severity | Count | Key themes |
|---|---:|---|
| CRITICAL | 0 | No confirmed critical exploit in local baseline; see H-01/H-03 for conditions that become critical if exposed/deployed as-is |
| HIGH | 5 | Shared static internal token + exposed internal ports; logout/suspension token revocation gap; payment integrity/refund & simulated payments; production JWT key fallback/placeholder secrets; no internal call timeouts/resilience across transactions |
| MEDIUM | 8 | Error handling 500s; `X-Forwarded-For` rate-limit spoofing; permissive local CORS defaults; public Swagger/OpenAPI; upload validation/no AV/local storage; permitted webhook paths without handlers/signatures; incomplete DTO validation; plaintext PII/IMEI/attachments; no login lockout beyond rate limit |
| LOW | 3 | No production profiles/secret manager; weak local DB user separation; legacy local DB/role state |
| INFORMATIONAL | 7 | Verified controls that pass (roles, ownership, SQLi, hashing, token rotation, admin bootstrap, logging, OpenAPI status) |

---

## 2. Detailed Findings

### HIGH

#### H-01 — Shared static default internal token; internal API reachable directly on service ports
- **Evidence:** Every internal controller (`/internal/v1/**`) validates `X-Internal-Token` with `MessageDigest.isEqual` against `revocart.internal.token`; default local value is committed in source/config and `.env.example`. Spring Security permits `/internal/**` in all services and delegates to controller check. Services run/bind on distinct ports (8081, 8083–8089) reachable directly, independent of gateway (gateway denies `/api/v1/internal/**` and has no `/internal/**` route).
- **Runtime evidence:** Valid token calls succeeded (inventory/catalog/identity/orders/payments/operations/support). Wrong/missing token rejected 403 on all tested internal endpoints except identity internal (500 bug, M-01). Direct service URLs were used for internal calls (e.g., port 8083 from clients); services are not bound to localhost-only in config.
- **Impact:** Anyone who knows/guesses the default token and can reach a service port can read internal stats/PII aggregates, adjust catalog stock, confirm orders as paid (via payment internal/order endpoints if callable), record selling payouts, create inventory acquisitions, etc., bypassing gateway authorization. Critical if any environment is reachable with default token; high in current local baseline.
- **Recommendation:** Remove committed default; mandate env/secret injection and fail startup if missing in non-local; use per-service credentials/mTLS or signed short-lived service tokens with scopes; bind service ports to private network; network policies; rotate token; restrict `/internal/**` at Spring Security too; monitor/audit internal access.

#### H-02 — Logout and account status changes do not invalidate access tokens across services promptly
- **Evidence:** `AuthServiceImpl.logout` revokes refresh session/family (and audit `USER_LOGOUT`/`LOGOUT_ALL_SESSIONS`) but does not increment `tokenVersion`. `AccountStateTokenValidator` (checks ACTIVE + tokenVersion) is wired only into identity's own `JwtDecoder` (`SecurityConfig` uses local public key). All other services use `NimbusJwtDecoder.withJwkSetUri(...)` with default timestamp/issuer validators only (no account-state validator). Access token TTL is 15 minutes.
- **Runtime evidence:** After logout, refresh failed (401), but the previously issued access token continued to access `GET /api/v1/users/me` (200) until expiry. Account suspension/status changes verified only within identity semantics; no propagation check exists in other services.
- **Impact:** Stolen/leaked access tokens remain usable after user logout or account suspension/deactivation on all non-identity services for up to 15 minutes; identity rejects immediately (tokenVersion/ACTIVE), creating inconsistent auth behavior. For compromised accounts, suspension is not immediate across configured services.
- **Recommendation:** Decide product policy (immediate revocation vs TTL). For immediate revocation, propagate tokenVersion/status validation via shared library or gateway/central session introspection, increment tokenVersion on logout (if desired), document TTL; otherwise reduce access TTL and clearly document residual validity.

#### H-03 — Payment integrity: simulated payments, no gateway verification/refunds, paid-cancel inconsistency
- **Evidence:** `PaymentService.createPurchasePayment` generates `SIM-…` gateway reference, no external PSP call; marks `SUCCESS` after internal order confirmation. No webhook/signature/refund/reconciliation code. `OrderService.cancelOwn` restores stock and cancels `CONFIRMED` orders without notifying payment service or refunding. Selling payouts recorded by admin with `COMPLETED` outcome and arbitrary/`SIM-…` reference.
- **Runtime evidence:** Purchase payment created `SIM-…` and order confirmed; buyer cancelled confirmed order → stock restored, order `CANCELLED`, payment remained `SUCCESS`; fake payment webhook route returned 500 (no handler). Good controls observed: amount/currency derived from order, ownership verified, duplicate-success check.
- **Impact:** Direct financial loss/inconsistent accounting if treated as real payments; no ability to verify money received/refunded; potential fraud via admin-recorded payouts; misleading `gatewayReference`.
- **Recommendation:** Treat as non-production placeholder. Before any real money: real PSP integration, signed/verified webhooks with raw-body HMAC + replay protection, idempotency/DB constraints, refund/cancel saga linking orders and payments, reconciliation/settlement, maker-checker/audit for payouts; disable simulated payment endpoints in production profiles.

#### H-04 — Production JWT key fallback & placeholder secrets; no production profile/secrets management
- **Evidence:** `JwtTokenProvider` loads RS256 private/public PEM from `REVOCART_JWT_PRIVATE_KEY_PEM`/`REVOCART_JWT_PUBLIC_KEY_PEM`; if blank it generates an ephemeral 2048-bit RSA key and logs a warning ("Access tokens will stop working after a restart"). `.env.example` contains local placeholder DB/MinIO credentials and default internal token; no `application-prod.yml`, no secrets manager integration, no startup fail-fast for missing keys/secrets. Local runtime smoke used an ephemeral key.
- **Impact:** In multi-instance or restarting deployments without configured PEM keys, tokens issued by one instance/restart are rejected by others or after restart (auth outage); default credentials may leak into shared environments if `.env` copied; no environment hardening.
- **Recommendation:** Fail startup in non-local profiles when PEM keys/secrets missing; store keys/secrets in secrets manager/KMS; rotation runbook/JWKS multi-key support; production profile with strict CORS, no dev OTP exposure, no Swagger, least-privilege DB credentials; remove placeholders from production templates.

#### H-05 — Internal REST calls lack timeouts/retries/circuit breakers and often run inside DB transactions
- **Evidence:** All `RestClient` clients built via `RestClient.builder().baseUrl(...).defaultHeader(...)` without request factory timeouts, retry, or Resilience4j/circuit breaker dependency/config. Many client calls occur inside `@Transactional` service methods (inventory, operations, orders, payments, pricing). Gateway has 3s connect/15s response timeout, but direct internal calls have no explicit timeout.
- **Impact:** A slow/hung downstream service (catalog, orders, payments, inventory, notifications, identity JWKS) can block caller threads/DB connections/locks, cascading outage and exhausting Hikari pools; transaction-level locks worsen it. Gap is availability/security-adjacent (DoS amplification).
- **Recommendation:** Configure connect/read timeouts per client; only retry idempotent calls; add circuit breakers/bulkheads/time limiters; move remote calls out of DB transactions or adopt outbox/saga; monitor latencies/failures; validate timeouts in tests.

### MEDIUM

#### M-01 — Inconsistent error handling returns 500 for client errors and internal token failures
- **Evidence:** Global exception handlers in catalog/inventory/identity/etc. lack handlers for `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException`, `NoResourceFoundException`/`NoHandlerFoundException`, `ResponseStatusException` etc.; generic exception mapping returns 500 `INTERNAL_ERROR`.
- **Runtime evidence:** Catalog `GET /api/v1/products?page=abc` → 500; inventory `GET /api/v1/inventory/availability` without `productIds` → 500; identity `/internal/v1/identity/stats` with missing/wrong token/buyer bearer → 500 (expected 403); gateway-routed unimplemented paths (`/api/v1/search/phones`, `/api/v1/pricing/products/{id}`, `/api/v1/repairs`, `/api/v1/admin/promotions`, `/api/v1/webhooks/payments/fake`, `/api/v1/webhooks/notifications/fake`) → 500 from downstream instead of 404. Error responses did not expose stack traces in observed smoke; body uses generic code/message.
- **Impact:** Frontend/API clients cannot distinguish bad requests/not-found from server faults; masking of actual issues; potential accidental information leakage depending on handler messages; operational noise.
- **Recommendation:** Add explicit exception handlers globally (400 validation/type/missing param, 401, 403 including `ResponseStatusException`, 404 unknown route, 405, 409, 415); consistent `ErrorResponse`; add tests for each; ensure generic handler logs trace ID but returns safe message.

#### M-02 — Rate limiting can be bypassed via spoofed `X-Forwarded-For`; only edge/auth endpoints limited
- **Evidence:** `GatewayRateLimitWebFilter.resolveClientKey` reads `X-Forwarded-For` first, then remote address; `AuthRateLimitFilter` in identity similarly prefers `X-Forwarded-For` (`clientKey(request)`) before `remoteAddr`. No trusted-proxy validation/hop stripping at gateway config. Direct service ports bypass gateway rate limits entirely; only identity has auth-specific limiter; other endpoints rely solely on gateway.
- **Impact:** Attacker can vary `X-Forwarded-For` to bypass login/OTP/checkout/payment rate limits (credential stuffing/OTP brute force/abuse), or reach services directly to bypass gateway limits; rate limiter also falls back to per-instance memory (limits not shared cluster-wide when Redis fails).
- **Recommendation:** Derive client IP from actual connection/gateway-trusted header chain only; ignore client-supplied XFF unless gateway overwrites it; configure trusted proxies; restrict service ports; add rate limits at services or service mesh; strengthen lockout/CAPTCHA/OTP attempt tracking per account/IP; verify Redis availability alerting.

#### M-03 — Permissive local CORS defaults (`http://localhost:*`, credentials true at gateway/identity)
- **Evidence:** Gateway CORS allowed-origin-patterns `http://localhost:*` with `allowCredentials(true)`; identity SecurityConfig same pattern with `allowCredentials(true)`; catalog/other services have similar localhost wildcard patterns (no credentials flag observed in most service configs). No environment-specific allowlist property in services.
- **Impact:** In production/local shared host scenarios any localhost origin (including malicious local app/port) can make credentialed/bearer requests; not production-safe configuration; if deployed unchanged, broad origin trust.
- **Recommendation:** Externalize allowed origins per environment; exact origins in production; avoid wildcard with credentials; confirm frontend dev origin/port; add CORS tests and config validation.

#### M-04 — Swagger/OpenAPI and Actuator endpoints exposed by default
- **Evidence:** All services and gateway permit `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`; `/actuator/health/**` and `/actuator/info` public; `/actuator/metrics`/`prometheus` exposed in config but observed 401 without auth. Runtime: identity `/v3/api-docs` and gateway `/v3/api-docs` 200 OpenAPI 3.1.0; `/swagger-ui/index.html` 200.
- **Impact:** Information disclosure of full API surface/schemas in production; actuator `info` empty `{}` observed; metrics protected (good) but management port shared with app port and exposure includes metrics/prometheus.
- **Recommendation:** Disable Swagger/OpenAPI in production profile or restrict to internal/admin network; restrict actuator endpoints/use separate management port; ensure health details not public (`show-details: when_authorized` allowed health only).

#### M-05 — Upload validation relies on client MIME type; local filesystem storage; no malware/content scanning
- **Evidence:** `AcquisitionUploadService.store`: max 10MB, content-type allowlist (`image/jpeg`, `image/png`, `image/webp`, `application/pdf`) read from multipart header, generates UUID storage key with extension from content type, resolves path under `uploadRoot` with normalize/startswith guard; original filename sanitized via basename and truncation; download sets `Content-Disposition: attachment; filename="<original with quotes stripped>"` and content type from stored metadata. No magic-byte sniffing, AV scan, image re-encoding, encryption at rest, or retention/cleanup. Stored on local disk under configurable upload dir.
- **Runtime evidence:** JPEG upload 201; `.txt` rejected 400 `UNSUPPORTED_FILE_TYPE`; download endpoint authorization behavior exercised (file served only to owner/admin per service code).
- **Impact:** Attacker can upload malicious content with spoofed MIME (e.g., HTML/script polyglot named `.jpg`/`.pdf`); download served as attachment with stored content type reduces inline execution risk but not eliminated for all clients; local disk fills up/no AV; crash between DB/file leaves orphans.
- **Recommendation:** Validate magic bytes/parse media; malware scanning/quarantine; serve with `X-Content-Type-Options: nosniff`, safe encoded filename (`filename*=UTF-8''...`), force generic content type or re-encode images; size/rate limits per user; quotas/retention; move to object storage with private buckets/signed URLs; encrypt at rest; sanitize original filename on download fully (header injection risk via CR/LF if stored original contains them — sanitize control chars).

#### M-06 — Webhook endpoints permitted unauthenticated without handlers/signature verification
- **Evidence:** Gateway permits `/api/v1/webhooks/**` and routes `/api/v1/webhooks/payments/**`, `/api/v1/webhooks/fulfillment/**`, `/api/v1/webhooks/notifications/**`; services permit corresponding matchers. No webhook controllers/handlers exist in payments/orders/support. Runtime fake webhook paths returned 500 (no handler) via gateway.
- **Impact:** Currently no state-changing handler; but publicly permitted unauthenticated prefix is dangerous when handlers are added, and routes expose unimplemented paths returning 500. Future implementers could forget signature verification.
- **Recommendation:** Remove webhook routes/matchers until implemented, or implement with mandatory raw-body HMAC signature verification, timestamp tolerance/replay cache, idempotent event store, IP allowlist if provider supports, provider-specific secrets in secrets manager, and tests for invalid signatures/replay; ensure gateway doesn't apply JWT auth to webhook routes but does enforce provider verification in service.

#### M-07 — Bean Validation coverage limited; several DTOs rely on manual checks
- **Evidence:** Validation annotations count: identity 73 across 15 files; catalog 11 across 2 files; **0 validation annotations in inventory, pricing, orders, payments, operations, support, reporting**. `@Valid` only identity/catalog controllers. Other services accept record DTOs/maps and validate in service methods (some checks present e.g., payment method whitelist, selling request fields), but malformed types/missing/oversized strings may produce 500 or DB constraint errors (as seen `page=abc`, missing `productIds` 500). Pagination size clamping varies (e.g., payments clamps 1..100; catalog/others need manual inspection/behavior).
- **Impact:** Input robustness/error consistency risk; possible 500s from DB constraint violations, excessive payload sizes/resource exhaustion; inconsistent client validation story.
- **Recommendation:** Add Bean Validation annotations + `@Valid` consistently; global handler for `MethodArgumentNotValidException`/`ConstraintViolationException`/`HttpMessageNotReadableException`; bound page/size; limit payload/string sizes and upload counts; add DTO validation tests.

#### M-08 — Plaintext PII/IMEI and attachment metadata at rest; no retention/encryption/masking
- **Evidence:** Identity stores email/phone/profile; orders store shipping name/phone/address; operations stores customer/device details, IMEI/serial, messages, attachment metadata; inventory stores IMEI/serial/cost; support tickets/messages/notifications store content. No column-level encryption/tokenization, masking in admin responses (verified admin views return customer/contact details as designed), audit retention, or data deletion/anonymization job. Password/OTP hashes (BCrypt) and refresh token hashes (SHA-256) are properly hashed (good). Logs scanned: no sensitive values logged (only generic warn in JWT provider and notification failure user ID/type/class; notification failure logs `user` UUID, not PII).
- **Impact:** Data exposure if DB/backup/local upload dir compromised; compliance risk (GDPR/DPDP/PCI scope) for PII/IMEI; local upload files unencrypted on disk; no retention controls.
- **Recommendation:** Encrypt PII/IMEI columns or use tokenization/KMS; mask in logs/admin UI where not needed; restrict admin PII access/audit reads; encrypted backups; retention/anonymization policies; encrypt upload storage and secure file permissions; DLP/access reviews.

#### M-09 — Authentication brute-force/abuse controls rely mainly on rate limits; OTP exposure option exists
- **Evidence:** Identity validates password via BCrypt; OTP hashed BCrypt, TTL 10m, max attempts 5, 6-digit pattern; refresh rotation with reuse detection revokes family (verified runtime); admin lockout guard protects last admin permission management (advisory lock); login/OTP rate limits configured at gateway (login 10/min, OTP 5/min) and identity (10 requests/1m default), Redis/local fallback. No per-account failed-login counter/lockout or CAPTCHA detected for buyers; OTP `expose-code` can be enabled via env (`REVOCART_OTP_EXPOSE_CODE`; default false, runtime smoke enabled it for testing only). Emails/phones treated as login identifiers; password policy min 8/max 128 (RegisterRequest; no complexity requirement observed).
- **Impact:** Credential stuffing/OTP brute force possible if rate-limit bypass (M-02) or distributed attacks; dev OTP exposure must never be enabled in production; moderate password policy.
- **Recommendation:** Enforce production config assertion `expose-code=false`; add account lockout/backoff after repeated failures; OTP verify attempt tracking already exists (confirm max attempts per challenge + rate by target); consider CAPTCHA/risk signals; stronger password policy/breach checks; alert on admin login anomalies; generic error messages for login/OTP (avoid account enumeration; current login returns `AUTH_INVALID_CREDENTIALS`, unverified account returns `AUTH_ACCOUNT_NOT_VERIFIED` which may reveal existence/state — review).

### LOW

#### L-01 — Only local environment configuration; no production profiles/secrets manager boundaries
- Evidence: default profile `local` in services; no `application-prod.yml`; local `.env.example` placeholders; no TLS/HSTS/security headers configured (some may be added at proxy later); service ports bind all interfaces by default. Related to H-04/M-03. Recommendation: production profiles + env validation + reverse proxy TLS/security headers (`HSTS`, `X-Content-Type-Options`, `X-Frame-Options`, CSP as applicable).

#### L-02 — Local PostgreSQL uses single superuser-like account for all services
- Evidence: all services use shared `POSTGRES_USER`/`POSTGRES_PASSWORD` local values; no per-service DB roles/least privilege configured. Recommendation: separate DB users/schemas with least privilege per service in all shared/prod environments; rotate credentials; restrict network DB access.

#### L-03 — Stale local identity DB at Flyway V6 retains legacy PARTNER role until migrated; legacy partner DB exists locally
- Evidence: pre-existing local `revocart_identity` (untouched, 0 users) at max V6 (V7/V8 not applied) still has legacy constraint/role seeds; `revocart_partner_procurement` DB exists locally outside current init SQL. Fresh migration chain ends with ADMIN/BUYER only (smoke verified). Recommendation: apply migrations to local dev DBs via normal startup; owner should remove legacy DB after confirming no needed data; document migration requirement in runbook.

---

## 3. Verified Controls (Pass / Informational)

| Area | Verification result | Evidence |
|---|---|---|
| Role model | **PASS** — only `ADMIN`/`BUYER` exist in fresh identity DB and enum; `chk_role_code` enforces ADMIN/BUYER after V8; no SELLER/PARTNER/AGENT roles/portals | Migrations V3/V8, live smoke schema, endpoint auth annotations, runtime admin/buyer tests |
| Gateway/admin/buyer separation | **PASS (with route-gap caveat)** — buyer denied `/api/v1/admin/**` at gateway and service (403); buyer denied direct admin identity endpoints; admin got 403 on admin-only? verified buyer 403; admin authorization works; unauth cart 401; raw `/api/v1/internal/**` denied | Runtime smoke |
| Customer ownership / IDOR | **PASS** — orders/payments/selling requests/tickets cross-customer access returned 404 (`ORDER_NOT_FOUND`, `PAYMENT_NOT_FOUND`, `SELLING_REQUEST_NOT_FOUND`, `TICKET_NOT_FOUND`); notifications filtered by JWT subject; buyer list/detail only own | Runtime smoke + service queries |
| Password/OTP/token storage | **PASS** — BCrypt for passwords and OTPs; opaque 48-byte refresh tokens stored as SHA-256 hashes; token reuse detection revokes family (verified old refresh reuse 401 and new token invalidated); OTP TTL 10m/max attempts 5; 6-digit pattern | Source `TokenHashUtil`, `AuthServiceImpl`, `SecurityConfig`; runtime refresh/logout tests |
| JWT signing/claims | **PASS (with H-04 key config caveat)** — RS256, issuer validation, non-PII authorization claims (subject/roles/permissions/staffId), short access TTL 15m, refresh 7d, JWKS public endpoint; identity enforces account state/tokenVersion | `JwtTokenProvider`, `AccountStateTokenValidator`, identity `SecurityConfig`; JWKS runtime |
| Admin bootstrap | **PASS** — no seeded admin account; CLI `--bootstrap-admin` only, reads email/password/full name from env, validates/refuses weak/repeated bootstrap, exits after attempt; no public endpoint | `AdminBootstrapRunner`, `AdminBootstrapService`, tests (`AdminBootstrap*IT`/unit) |
| Gateway header hygiene | **PASS** — strips client-supplied `X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token`; removes Cookie header; injects JWT-derived identity; correlation ID `X-Correlation-Id` propagated | `IdentityContextGlobalFilter`, gateway `application.yml`, docs/tests; runtime gateway calls |
| Internal token comparison | **PASS (mechanism) / FAIL (default token & identity 500)** — constant-time `MessageDigest.isEqual` in all internal controllers; valid vs wrong token tests passed 403 except identity 500 | Source scan + runtime |
| SQL injection | **PASS (no findings)** — all queries use `?` placeholders/parameter binding (`JdbcTemplate`); dynamic catalog ORDER BY uses whitelist switch/fallback; admin payment search appends static SQL fragments only | Source scan across SQL/query lines; no concatenated user input found |
| CSRF | **PASS for stateless bearer API** — CSRF disabled in all SecurityConfigs; session policy STATELESS; gateway strips Cookie header; JWT sent via Authorization header (no cookie auth observed). Re-evaluate if cookie-based auth is introduced | SecurityConfig scan, gateway `RemoveRequestHeader=Cookie` |
| Logging / sensitive data | **PASS (no secrets found in logs)** — log statements scanned; no passwords/OTP/tokens/authorization headers/PII logged; JWT provider warns generically; notification failure logs user UUID/type/exception class only; correlation ID in log pattern | Source scan |
| OpenAPI/Actuator auth | **PASS for metrics protection / M-04 docs exposure** — identity & gateway `/actuator/metrics` and `/actuator/prometheus` 401 without auth; `/actuator/health` 200 UP; `/actuator/info` 200 `{}`; `/v3/api-docs` 200 OpenAPI 3.1.0 public | Runtime probes |
| SQL/DB migrations integrity | **PASS** — Flyway applied cleanly in smoke; no cross-service DB access/FKs; audit log immutability trigger; identity unique constraints | Migrations, live schema |

---

## 4. Security Test Coverage Gaps

- Identity has meaningful automated tests (137, incl. 41 Testcontainers IT) covering auth, OTP, refresh rotation, bootstrap, lockout, outbox replay, rate limits, audit immutability; runtime smoke additional negative checks.
- Other modules mostly have Foundation/context + API security tests:
  - Inventory: `InventoryApiSecurityTest` (6), `InventoryStatusTest` (2), foundation tests.
  - Operations: `SellingRequestApiSecurityTest` (6), `AcquisitionStatusTest` (3), foundation tests.
  - Gateway: route/security/error/rate-limit tests (16).
  - Payment/Orders/Pricing/Catalog/Support: 3 tests each (foundation only) — no dedicated authorization/ownership/validation tests.
- No automated tests for: internal token rejection across most services (runtime smoke caught identity 500), gateway route gaps, malformed param 400 behavior, upload magic-byte/AV, webhook signatures (not implemented), CORS environment config, logout access-token behavior across services, XFF spoofing, payment refund/cancel consistency, concurrency/duplicate payment.

---

## 5. Prioritized Security Remediation

1. **Immediately (before any shared/frontend/production environment):** remove default internal token/fail-fast secrets; restrict service ports/network; fix identity internal 403; fix error handlers; fix logout/suspension propagation policy; set stable JWT keys in all shared envs.
2. **Before production:** real payment gateway/refunds/webhooks signature verification/reconciliation; remove/implement webhook matchers; fix paid-cancel/refund; add internal call timeouts/circuit breakers/outside-transaction orchestration; rate-limit trust boundary; CORS/prod profile/Swagger/actuator hardening; upload validation/AV/object storage; PII encryption/retention/least-privilege DB roles; login lockout/brute-force controls; observability/CI security scanning.
3. **Ongoing:** add negative/security tests per endpoint (auth matrix, ownership, validation, internal token, rate limits), dependency/secret scanning, threat model/pen test before launch.
