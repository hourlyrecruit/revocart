# Module 01 - Identity & Access Management

**Service:** `services/revocart-identity-service` (`revocart-identity-service`, port `8081`)
**Database:** `revocart_identity`
**Status:** `PARTIALLY IMPLEMENTED` — implemented finalized-model source baseline (uncommitted) reconciled against the expanded approved identity/security scope. Baseline auth/JWT/roles/permissions/outbox exist; Super Admin flag, permission groups + Redis cache, password complexity, lockout and unified audit are `PLANNED`/`OPEN BUSINESS DECISION`. MFA/TOTP was removed and is not supported.
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass (prior audit evidence is historical).

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Identity ERD](../architecture/05-service-erds.md#1-m01-identity--revocart_identity) · [Auth Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#1-authentication-otp-login-refreshlogout-and-jwt-validation) · [Security Standards](../architecture/02-api-security-and-integration-standards.md)

---

## 1. Responsibilities

- Customer (`BUYER`) registration, OTP verification, login, JWT access/refresh tokens, logout, JWKS publication (`IMPLEMENTED`).
- User profile self-service (`GET/PUT /api/v1/users/me`) (`IMPLEMENTED`).
- Public role catalog and role-permission mapping. **Only `ADMIN` and `BUYER` public roles exist** (`PublicRole` enum; DB constraint enforced by V8) (`IMPLEMENTED`).
- Internal staff identity provisioning and flat fine-grained identity permissions for ADMIN operators (`PARTIALLY IMPLEMENTED` — enforced only on identity admin endpoints).
- Admin customer listing; account status changes; user permissions/role permissions administration (`IMPLEMENTED`).
- Transactional outbox retry/replay administration and Kafka consumer reliability infrastructure (`IMPLEMENTED` in identity only; no domain event rollout across other services).
- Internal identity stats for reporting (`IMPLEMENTED` baseline; prior audit token-error response defect).

**Expanded scope not implemented in this module:** Super Admin privilege flag (`PLANNED`), permission groups with Redis caching (`PLANNED`), failed-login lockout/unlock (`PLANNED`), password complexity/breach/password-reset flow (`PLANNED`), email/SMS OTP delivery (`PLANNED`), cross-service permission enforcement (`PARTIALLY IMPLEMENTED`/`PLANNED`), unified tamper-evident audit (`PARTIALLY IMPLEMENTED`).

**Removed feature:** MFA/TOTP is not supported. Migration `V12__remove_mfa.sql` drops the MFA columns and tables.

---

## 2. Roles & Migration

- `ADMIN`: platform administrator; default identity permissions seeded via V5 (`IDENTITY_STAFF_CREATE`, `IDENTITY_PERM_MANAGE`, `IDENTITY_USER_STATUS`, `IDENTITY_ROLE_PERM_READ`, `IDENTITY_ROLE_PERM_MANAGE`) and V7 (`IDENTITY_OUTBOX_READ`, `IDENTITY_OUTBOX_REPLAY`).
- `BUYER`: customer buying products and selling used mobiles through the same account (`IMPLEMENTED`).
- No `SELLER`, `PARTNER`, or `AGENT` role is valid. Internal workforce job functions are not separate public roles; staff accounts use `ADMIN` with `is_internal_staff = TRUE`.
- `V8__consolidate_public_roles.sql`: migrates existing legacy `PARTNER` assignments to `BUYER`, removes legacy role mappings/role, enforces `CHECK (code IN ('ADMIN','BUYER'))`, updates `BUYER` description.
- Historical migrations V1/V3/V5 retain legacy seed references (`PARTNER`, retired-module permission codes) for Flyway immutability; new databases always end in the finalized two-role state.
- Registration creates `BUYER` in `PENDING_VERIFICATION`; there is no self-registration for `ADMIN`.
- One-time admin bootstrap: operator runs service with `--bootstrap-admin` plus `REVOCART_BOOTSTRAP_ADMIN_EMAIL`, `REVOCART_BOOTSTRAP_ADMIN_PASSWORD`, `REVOCART_BOOTSTRAP_ADMIN_FULL_NAME`. No public endpoint; process exits after attempt. Subject to admin self-lockout prevention rules on status/permission changes.

**Expanded role conflict:** approved scope defines **Super Admin as an `ADMIN` privilege flag**, not a new role. Current schema/JWT has no such flag (`is_internal_staff` and flat permissions only). Recorded as `OPEN BUSINESS DECISION` OD-04 (representation, grant/bootstrap rules, interaction with `IDENTITY_PERM_MANAGE`).

---

## 3. Implemented APIs

### Auth (`/api/v1/auth`)
- `POST /register` — register `BUYER` (email or E.164 phone; BCrypt password length 8–128; absent `PASSWORD_RESET` endpoint)
- `POST /otp/request` — generate BCrypt-hashed OTP challenge (`otp_challenges`, channel `SMS` when phone present else `EMAIL`; purpose `REGISTRATION`/`LOGIN`/`PASSWORD_RESET`; TTL 10m default, max attempts 5). `local` profile overrides `expose-code` default to `true` so response can include `devCode`.
- `POST /otp/verify` — verify OTP, activate `PENDING_VERIFICATION` account, return access + refresh tokens
- `POST /login` — login with credentials for `ACTIVE` account and issue tokens
- `POST /token/refresh` — refresh token hash lookup/rotation; reuse of revoked token revokes entire session family and audits `REFRESH_TOKEN_REUSE_DETECTED`
- `POST /logout` — authenticated; revokes optional presented refresh token and/or all sessions for user. Access tokens are not gateway-revoked until expiry; identity's DB `AccountStateTokenValidator` rejects changed account status/`tokenVersion` on identity-validated tokens, while other services/gateway validate signature/JWKS only.
- `GET /.well-known/jwks.json` — RSA signing key set

### Profile (`/api/v1/users`)
- `GET /me`, `PUT /me` — authenticated user's own profile.

### Admin (`/api/v1/admin/...`, `ROLE_ADMIN` + permission authority where listed)
- `POST /api/v1/admin/staff-users` (`IDENTITY_STAFF_CREATE`) — create internal staff account with temporary password (8–128 length validation)
- `PUT /api/v1/admin/users/{userId}/permissions` (`IDENTITY_PERM_MANAGE`)
- `POST /api/v1/admin/users/{userId}/status` (`IDENTITY_USER_STATUS`)
- `GET/PUT /api/v1/admin/roles/{roleCode}/permissions` (`IDENTITY_ROLE_PERM_READ` / `IDENTITY_ROLE_PERM_MANAGE`)
- `GET /api/v1/admin/customers` (`hasRole('ADMIN')` only) — customer listing/filter
- `GET /api/v1/admin/outbox-events/failed`, `GET /api/v1/admin/outbox-events/{eventId}`, `POST /api/v1/admin/outbox-events/{eventId}/replay` (`IDENTITY_OUTBOX_READ` / `IDENTITY_OUTBOX_REPLAY`)

### Internal (`/internal/v1/identity`, `X-Internal-Token` constant-time check)
- `GET /internal/v1/identity/stats` — stats (`totalUsers`, `buyers`, `admins`, `activeAccounts`). Prior audit: missing/wrong token returned `500 INTERNAL_ERROR` instead of 403 (no data leaked); not re-verified in this pass.

### Security/Rate Limiting

- Stateless resource server validates JWTs against local public key with `AccountStateTokenValidator` (DB lookup: `ACTIVE` + `tokenVersion` match). Other services use JWKS only.
- `AuthRateLimitFilter`/`AuthRateLimiter`: fixed-window limit on sensitive auth endpoints (default 10/min) using Redis when reachable, falling back to local in-memory counter; not failed-login account lockout.
- JWT claims: `iss`, `sub`, `roles`, `permissions`, `isInternalStaff`, `tokenVersion`, issued for RS256; no `staffId` claim in current issuer despite gateway supporting optional `X-Staff-Id` if present.
- Roles/permissions: `user_accounts`, `roles`, `user_roles`, `permissions`, `role_permissions`, `user_permissions` (flat codes; optional `location_scope` exists in schema but no permission groups/cache). `token_version` increments on status/permission changes in identity service paths.
- Password hashing: BCrypt. Password validation is `@Size(min=8,max=128)` only; no complexity/breach/history check. No password reset endpoint despite OTP purpose enum.
- Public endpoints: register, login, OTP request/verify, refresh, JWKS; logout authenticated; `/api/v1/admin/**` requires `ADMIN` plus permission method annotations where present.
- Internal `/internal/**` is `permitAll` at filter chain; controllers enforce token. Prior audit: identity stats error contract defect.
- Identity audit logs are append-only via DB trigger from V4 (`trg_identity_audit_logs_append_only`); other service audit tables lack DB triggers.

---

## 4. Data Model (12 tables, V1–V8)

- `user_accounts` (unique email/phone, contact-present check, status `PENDING_VERIFICATION/ACTIVE/SUSPENDED/DEACTIVATED`, `is_internal_staff`, `token_version`), `roles`, `user_roles`, `permissions`, `role_permissions`, `user_permissions`.
- `refresh_sessions` (unique `token_hash`, `family_id`, revoked/device/expiry fields), `otp_challenges` (channel/purpose checks, attempts, verified, expiry), `identity_audit_logs` (append-only trigger), `outbox_events` (+ V6 retry fields `next_retry_at`, `last_error`, `failed_at`), `processed_events`, `outbox_replay_audit`.
- Details and cardinalities in [Identity ERD](../architecture/05-service-erds.md#1-m01-identity--revocart_identity).

---

## 5. Limitations / Open Business Decisions

All are documented as `OPEN BUSINESS DECISION`/`PLANNED`; no source or schema was changed by this documentation update:

- **OD-04 (`OPEN BUSINESS DECISION`):** Super Admin as `ADMIN` privilege flag — representation, assignment/revocation, bootstrap, interaction with identity permissions.
- **OD-05 (`OPEN BUSINESS DECISION`):** Permission groups vs flat codes, Redis permission cache design/keys/TTL/eviction/invalidation, cross-service permission enforcement (non-identity services currently check role only), handling legacy retired-module permission seeds.
- **OD-06 (`OPEN BUSINESS DECISION`):** password complexity/breach policy, failed-login lockout threshold/duration/unlock path.
- **OD-12 (`OPEN BUSINESS DECISION`):** Production OTP/email/SMS delivery adapter (`PLANNED`; local profile exposes `devCode` only); production JWT key rotation/secrets management (see protected `docs/development/JWT-KEY-MANAGEMENT.md`; ephemeral keypair generated if PEM unset); Config Server backend (`PLANNED`, no config-server module).
- **OD-13 (`OPEN BUSINESS DECISION`):** unified cross-service audit immutability/export; identity internal stats error contract; API error contract consistency; testing/CI/observability (no CI workflow, no JaCoCo, no Java formatter).
- **D-05 (`OPEN BUSINESS DECISION`):** shared static `X-Internal-Token` remains local-dev mechanism; production service-to-service auth/rotation/mTLS/workload identity undefined.
- **Approved exclusion conflict (OD-03):** buyer notification inbox/read-unread exists in M09 despite approved exclusion; not owned by M01 but relevant to overall IAM/UX decisions.
- Historical identity tests: 96 unit + 41 Failsafe IT tests (9 suites) historically passed; 30 identity test Java files include 9 IT classes. Fresh execution status **`NOT VERIFIED`**.
