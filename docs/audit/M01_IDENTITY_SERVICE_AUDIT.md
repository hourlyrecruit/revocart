# M01 Identity & Access Service — Complete Workflow, API and Complexity Audit

**Scope:** `services/revocart-identity-service` (M01), its Flyway migrations, configuration, security classes, and the identity integration points in the gateway and peer services.

**Mode:** Static audit only. No source, schema, migration, config or database data was changed.

**Evidence baseline:** Current working tree source and `src/main/resources/db/migration/V1`–`V12`. All file paths below are relative to the repository root. JSON examples use illustrative, redacted values; they are not seeded records.

---

## 1. Overall Module Architecture

### 1.1 Responsibilities owned by M01

M01 owns the identity and access data for RevoCart:

- User accounts (`user_accounts`): registration, contact identity (email and/or phone), password hash, account status, internal-staff flag, token version, failed-login/lockout fields, timestamps.
- Public roles (`roles`): `ADMIN` and `BUYER` only after V8.
- Permission catalog (`permissions`) and mappings: role permissions, direct user permissions, and permission groups/group permissions.
- Authentication: registration, OTP request/verify, login, refresh-token rotation/reuse detection, logout, password reset, account activation/deactivation.
- Token issuance: RS256 JWT access tokens and opaque refresh tokens.
- Authorization metadata: roles and effective permission codes are placed in the JWT. M01 enforces identity-admin permissions locally; peer services enforce their own permissions from the token claims.
- JWKS publication for gateway and peer-service token verification.
- Security audit logging (`identity_audit_logs`, append-only at DB level).
- Identity outbox events to Kafka, failed-event administration/replay, and staff-offboarding consumption.
- One-time administrator bootstrap command.
- Internal identity stats endpoint used by reporting.

### 1.2 Package structure

| Package | Main classes | Responsibility |
|---|---|---|
| `bootstrap` | `AdminBootstrapRunner` | Runs only when `--bootstrap-admin` is passed; exits after the attempt. |
| `client` | `NotificationInternalClient` | Synchronous HTTP client to the notification service `/internal/v1/notifications`. |
| `config` | `IdentityProperties`, `RateLimitConfig`, `CorrelationIdFilter`, `OpenApiConfig`, `KafkaConsumerConfig` | Configuration properties, auth rate-limit filter registration, correlation ID, OpenAPI, Kafka config. |
| `controller` | `AuthController`, `UserController`, `AccountSecurityController`, `AdminController`, `AdminCustomerController`, `AdminOutboxController`, `InternalIdentityController`, `JwksController` | REST endpoints. |
| `dto.request` / `dto.response` | 15 request records, 8 response records | API contracts; request DTOs directly reference entity/security enums. |
| `entity` | 19 entity/enum classes (`UserAccount`, `Role`, `UserRole`, `Permission`, `RolePermission`, `UserPermission`, `PermissionGroup`, `GroupPermission`, `UserPermissionGroup`, `RefreshSession`, `OtpChallenge`, `IdentityAuditLog`, `PasswordHistory`, `OutboxEvent`, `OutboxReplayAudit`, `ProcessedEvent`, `AccountStatus`, `OtpChannel`, `OtpPurpose`) | JPA mappings. |
| `event.consumer` | `StaffOffboardedConsumer` | Kafka consumer for `StaffOffboarded`; idempotent via `processed_events`. |
| `event.producer` | `OutboxService`, `OutboxRelayScheduler` | Transactional outbox write and scheduled Kafka publish with retry/backoff. |
| `exception` | `IdentityException`, `GlobalExceptionHandler`, `ErrorResponse`, `BootstrapException` | Error contract and exception translation. |
| `mapper` | `IdentityMapper` | Maps user + roles + direct permissions to `UserProfileResponse`. |
| `repository` | 15 Spring Data repositories | DB access, including native SQL for advisory locks, lockout guard, and bulk token-version updates. |
| `security` | `SecurityConfig`, `JwtTokenProvider`, `IdentityJwtAuthenticationConverter`, `AccountStateTokenValidator`, `TokenRevocationService`, `AuthRateLimitFilter`, `AuthRateLimiter`, `PublicRole` | Filter chain, JWT signing/validation, converter, Redis revocation, local rate limiting, public role enum. |
| `service` / `service.impl` | `AuthServiceImpl`, `UserProfileServiceImpl`, `AccountSecurityServiceImpl`, `AdminIdentityServiceImpl`, `RolePermissionServiceImpl`, `PermissionGroupServiceImpl`, plus concrete `AdminBootstrapService`, `AdminCustomerService`, `AdminLockoutGuard`, `IdentityAuditRecorder`, `OutboxAdminService`, `PasswordBreachService`, `TokenHashUtil` | Business logic. Six services use interface + implementation; others are concrete classes. |

### 1.3 Layer interaction

- **Controller layer:** thin REST adapters. Reads caller ID from `@AuthenticationPrincipal Jwt` (`jwt.getSubject()`), validates DTOs with `@Valid`, and relies on `@PreAuthorize` for fine-grained admin permission checks.
- **Service layer:** contains transactions, business rules, token issuance, audit/outbox writes. `@Transactional` is used on write methods; `readOnly = true` on read methods. Some service methods catch/ignore external failures or rely on `noRollbackFor = IdentityException.class`.
- **Repository layer:** Spring Data JPA entities. `AdminCustomerService` uses raw `JdbcTemplate`; `AdminLockoutGuard` uses native SQL via `EntityManager`; `UserAccountRepository` has advisory-lock and bulk-update JPQL/native queries.
- **Entity layer:** JPA entities directly mirror tables. No JPA relationships are used for most child records (only lazy `@ManyToOne` for role/permission display); foreign keys live in migrations.
- **DTO layer:** request/response Java records. `IdentityMapper` is used only for `UserProfileResponse`; other response mappings are inline in services. `AdminCustomerService` defines nested response records.

### 1.4 Authentication and authorization architecture

- **Authentication:** Spring Security OAuth2 Resource Server with JWT. M01's own `JwtTokenProvider` signs access tokens. Login/OTP/refresh issue tokens; logout and refresh rotation use DB/Redis state. Passwords use `BCryptPasswordEncoder`.
- **Authorization:** two mechanisms combined:
  1. JWT claims contain `roles` (`ADMIN`, `BUYER`) and effective `permissions` (role + group + direct grants).
  2. `IdentityJwtAuthenticationConverter` turns roles into `ROLE_<ROLE>` and permissions into raw authorities. Controllers use `@PreAuthorize("hasAuthority('...')")`; `SecurityConfig` also has URL-level rules.
- **Gateway authorization:** Gateway checks `ROLE_ADMIN` for `/api/v1/admin/**`, `ROLE_ADMIN` or `ROLE_BUYER` for buyer/admin shared paths, public paths, and denies `/api/v1/internal/**`. Gateway also checks Redis for revoked JTI and stale `tokenVersion`.
- **Peer services:** each service validates the JWT locally using M01's JWKS URI (`revocart.security.jwt.jwk-set-uri`, default `http://localhost:8081/api/v1/auth/.well-known/jwks.json`) and its own `RevocartJwtAuthenticationConverter`, then enforces role/permission rules.

### 1.5 Inter-service communication and dependencies on M01

| Service | How it uses M01 | Evidence |
|---|---|---|
| `revocart-gateway` | Routes `/api/v1/auth/**`, `/api/v1/users/**`, `/api/v1/admin/staff-users/**`, `/api/v1/admin/users/**`, `/api/v1/admin/customers/**`, `/api/v1/admin/roles/**`, `/api/v1/admin/outbox-events/**` to identity. Fetches JWKS for JWT validation. Checks Redis revocation data written by identity. | `infrastructure/revocart-gateway/src/main/resources/application.yml` lines 26–29, 66; `GatewaySecurityConfig`, `IdentityContextGlobalFilter`, `TokenRevocationGlobalFilter`. |
| All 9 business services | Validate JWTs with identity JWKS. They trust identity-issued roles/permissions; none calls M01 per request. | Each service `src/main/resources/application.yml` has `revocart.security.jwt.jwk-set-uri`; each service has `security/SecurityConfig.java` and `RevocartJwtAuthenticationConverter.java`. |
| `revocart-reporting-service` | Calls `GET /internal/v1/identity/stats` with `X-Internal-Token` for customer stats. | `services/revocart-reporting-service/src/main/resources/application.yml` lines 35, 41; `ReportingService.java` line 71. |
| `revocart-support-notification-service` | Receives best-effort HTTP calls from M01 to `/internal/v1/notifications` for OTP/password-reset delivery. | `NotificationInternalClient.java`; `application.yml` `revocart.services.notification-url`. |
| M08 Operations / Workforce | Publishes `StaffOffboarded` to Kafka; M01 consumes `revocart.workforce.staff.v1` to deactivate staff and revoke sessions. | `StaffOffboardedConsumer.java`. |
| Kafka consumers (other services) | M01 publishes `UserAccountRegistered`, `OtpRequested`, `UserAccountStatusChanged`, `UserPermissionsChanged` to `revocart.identity.account-status.v1` via transactional outbox. | `OutboxService.java`. |

M01 dependencies: PostgreSQL, Redis (permission cache, rate limiter, token revocation), Kafka (outbox relay + staff-offboarded consumer), notification service (HTTP), HIBP (`api.pwnedpasswords.com`), `revocart-common` (`EventEnvelope`, `OutboxEvent`/status/repository), Nimbus JOSE, SpringDoc, Actuator/Micrometer.

### 1.6 Architecture diagram

```mermaid
flowchart LR
    Client[Browser / API Client] --> GW[Gateway :8080]
    GW -->|/api/v1/auth/**, /api/v1/users/**, /api/v1/admin/identity routes| API[M01 Identity Service :8081]
    GW -->|validates JWT via JWKS| JWKS[M01 JWKS endpoint]
    GW -->|checks revoked JTI / tokenVersion| Redis[(Redis)]
    GW --> Other[Other RevoCart Services]

    subgraph M01[M01 Identity Service]
        C[Controllers] --> S[Services]
        S --> R[Repositories / JdbcTemplate / EntityManager]
        R --> DB[(PostgreSQL revocart_identity)]
        S --> SEC[Security: JwtTokenProvider / AccountStateTokenValidator / TokenRevocationService / AuthRateLimiter]
        S --> OUT[OutboxService]
        S --> NOTIF[NotificationInternalClient]
        OUT --> ORELAY[OutboxRelayScheduler]
    end

    SEC --> Redis
    ORELAY --> Kafka[(Kafka)]
    Kafka --> WORKFORCE[M08 Workforce]
    Kafka --> StaffConsumer[StaffOffboardedConsumer]
    StaffConsumer --> S
    Other -->|JWKS URI| JWKS
    Reporting[Reporting Service] -->|/internal/v1/identity/stats + X-Internal-Token| API
    HIBP[(HaveIBeenPwned API)] <-->|k-anonymity range query| S
```

---

## 2. Complete Authentication Workflows

Common API error shape (`ErrorResponse`): `timestamp`, `status`, `code`, `message`, `path`, `correlationId`, `fieldErrors[]` where each field error has `field`, `code`, `message`.

### 2.1 Registration

- **API:** `POST /api/v1/auth/register` (public).
- **Controller:** `AuthController.register`.
- **Service:** `AuthServiceImpl.register` (`@Transactional`).
- **Tables:** `user_accounts`, `password_history`, `roles` (read), `user_roles`, `otp_challenges`, `identity_audit_logs`, `outbox_events`.
- **Validations:** `fullName` 2–150, `email` valid/optional, `phone` E.164/optional, `password` required/size 8–128 at DTO level; `requestedRole` required. Service rejects `ADMIN` (`403 IDENTITY_INVALID_ROLE_REQUEST`), requires at least one of email/phone (`400 VALIDATION_FAILED`), rejects duplicate email/phone (`409 IDENTITY_DUPLICATE_EMAIL_OR_PHONE`), enforces password policy (minimum 12, upper/lower/digit/symbol, HIBP breach check), normalizes email to lowercase and trims phone. Requested role must exist in DB (`500 ROLE_NOT_FOUND` if missing).
- **Writes:** creates `UserAccount` with `account_status=PENDING_VERIFICATION`, `is_internal_staff=false`, tokenVersion 0; stores initial hash in `password_history`; assigns `user_roles`; creates 6-digit OTP hashed with BCrypt for `target = phone if present else email`, `channel = SMS if phone else EMAIL`, `purpose=REGISTRATION`, TTL from `revocart.identity.otp.ttl` (default 10m); writes audit `USER_REGISTERED`; enqueues outbox event `UserAccountRegistered` on `revocart.identity.account-status.v1`.
- **Response:** `201` `RegisterResponse {userId, accountStatus, roles, message}`.
- **Failure:** 400 validation/password weak/breached; 403 ADMIN requested; 409 duplicate.

### 2.2 OTP request

- **API:** `POST /api/v1/auth/otp/request` (public; rate-limited).
- **Controller:** `AuthController.requestOtp`.
- **Service:** `AuthServiceImpl.requestOtp` (`@Transactional`).
- **Tables:** `user_accounts` (lookup), `otp_challenges`, `outbox_events`.
- **Validations/behavior:** target trimmed; if user exists and is `SUSPENDED` → 403 `AUTH_ACCOUNT_SUSPENDED`; `DEACTIVATED` → 403 `AUTH_ACCOUNT_DEACTIVATED`. Creates a challenge even when no user exists (userId null) and returns a generic success response. For existing users: enqueues `OtpRequested` and synchronously calls `NotificationInternalClient.sendOtp` (failure is caught and logged). OTP is 6 digits, BCrypt-hashed, attempts start at 0, expiry from `otp.ttl` (default 10m). Client chooses `channel` and `purpose` from fixed enums.
- **Response:** `200` `OtpRequestResponse {target, expiresAt, message:"OTP challenge generated.", devCode}`. `devCode` is the raw code only when `revocart.identity.otp.expose-code=true` (default false in base config, default true in `local` profile via `REVOCART_OTP_EXPOSE_CODE`), else `null`.
- **Failure:** 400 validation; 403 suspended/deactivated; 429 `RATE_LIMIT_EXCEEDED` (identity filter and gateway can both limit `/otp/**`).

### 2.3 OTP verification and account activation

- **API:** `POST /api/v1/auth/otp/verify` (public; rate-limited).
- **Controller:** `AuthController.verifyOtp`.
- **Service:** `AuthServiceImpl.verifyOtp` (`@Transactional(noRollbackFor = IdentityException.class)`).
- **Tables:** `otp_challenges`, `user_accounts`, `user_roles`, `role_permissions`, `permission_groups`/`group_permissions`/`user_permission_groups`, `user_permissions`, `refresh_sessions`, `identity_audit_logs`, `outbox_events`.
- **Validations/behavior:** finds latest unverified challenge by target (case-insensitive) + purpose. Rejects if missing, expired, or `attempts >= otp.max-attempts` (default 5) with `400 AUTH_OTP_INVALID_OR_EXPIRED`. Wrong OTP increments attempts, saves (persisted because `noRollbackFor`), and throws 400. On success marks verified, finds user by identifier (`@` → email else phone). If `PENDING_VERIFICATION`, sets `ACTIVE`, saves, enqueues `UserAccountStatusChanged`. Then `assertActiveForAuth` rejects SUSPENDED/DEACTIVATED/PENDING. Records audit `OTP_VERIFIED`; issues tokens with a new refresh family UUID. **Note:** tokens are issued for any accepted OTP purpose, including `PASSWORD_RESET` and `LOGIN`.
- **Response:** `200` `AuthTokenResponse` (same shape as login).
- **Failure:** 400 invalid/expired/attempts; 403 account status; 429 rate limit.

### 2.4 Login and credential validation

- **API:** `POST /api/v1/auth/login` (public; rate-limited).
- **Controller:** `AuthController.login`.
- **Service:** `AuthServiceImpl.login` (`@Transactional`).
- **Tables:** `user_accounts` (read/write failed counts), `refresh_sessions`, `identity_audit_logs`, `outbox_events` (none on login), plus permission tables during token issuance.
- **Validations/behavior:** identifier trimmed; `@` → `findByEmailIgnoreCase`, otherwise `findByPhone`. Missing user → `401 AUTH_INVALID_CREDENTIALS`. Existing lock (`locked_until` in future) → `423 AUTH_ACCOUNT_LOCKED` (+ `LOGIN_FAILED` audit reason `ACCOUNT_LOCKED`). Password verified with BCrypt. Wrong password increments `failed_login_count`; at 5 failures sets `locked_until = now + 15 minutes` and resets count to 0; then throws `401 AUTH_INVALID_CREDENTIALS`. Success resets failed count and lock, saves, calls `assertActiveForAuth`, records `USER_LOGIN`, issues tokens. **Important source-level defect:** `login` is `@Transactional` without `noRollbackFor`, and `IdentityException` is a `RuntimeException`; therefore the wrong-password write (counter/lock) and `LOGIN_FAILED` audit are rolled back when the exception is thrown.
- **Response:** `200` `AuthTokenResponse {accessToken, refreshToken, tokenType:"Bearer", expiresInSeconds, user:{userId, roles, isInternalStaff}}`.
- **Failure:** 400 validation; 401 invalid credentials; 403 suspended/deactivated/pending (`AUTH_ACCOUNT_NOT_VERIFIED`); 423 locked; 429 rate limit.

### 2.5 Password hashing and verification

- `SecurityConfig.passwordEncoder()` returns `new BCryptPasswordEncoder()` (default strength).
- Password hashes stored in `user_accounts.password_hash` and `password_history.password_hash`.
- Verification uses `passwordEncoder.matches(raw, hash)` in login, OTP verify, and password-reset confirm.
- Registration and reset use `validatePasswordPolicy` (minimum 12, upper/lower/digit/symbol, HIBP check via `PasswordBreachService`, which reacts to HTTP failures by returning false). Login does not re-check policy.
- Password reset checks the top 5 `password_history` rows for reuse.
- History behavior: registration saves the new hash once; reset also saves the current (old) hash before setting the new one; the new password hash is not added to `password_history` after reset. The pre-change current hash is therefore stored again, creating a duplicate and leaving history one change behind. Bootstrap and staff creation do not write password history.

### 2.6 JWT access-token generation

- **Service:** `JwtTokenProvider.issueAccessToken(UserAccount user, List<String> roles, List<String> permissions)`, called only from `AuthServiceImpl.issueTokenBundle`.
- **Claims:** `iss` (default `https://auth.local.revocart.internal`), `sub` = user UUID, `jti` = random UUID, `iat`, `exp` = now + `access-token-ttl` (default 15m), `roles`, `permissions`, `isInternalStaff`, `tokenVersion`.
- **Signing:** RS256 with Nimbus JOSE. Key loaded from `revocart.identity.jwt.private-key-pem` / `public-key-pem`; if absent and profile is not prod/production/staging and `require-configured-keys` is false, an ephemeral 2048-bit RSA key is generated and a warning logged. Tokens signed with an ephemeral key stop working after restart. `kid` = configured key ID (default `revocart-identity-key-1`). Public JWK is exposed at `/api/v1/auth/.well-known/jwks.json`.
- Effective permissions come from `PermissionGroupService.effectivePermissions(userId)` = union of role permissions + group permissions + direct user permissions, with Redis cache `perm:effective:<userId>` for 300s.
- `AuthServiceImpl.issueTokenBundle` also publishes `tokenVersion` to Redis (`revocart:usertv:<userId>`, 24h TTL) and returns the raw refresh token.

### 2.7 Refresh-token generation and validation

- Refresh token: 48 random bytes, Base64URL without padding (`TokenHashUtil.generateOpaqueToken()`). Only SHA-256 hex hash is stored in `refresh_sessions.token_hash`. Each login/verify starts a new `family_id`; refresh keeps the same family.
- **API:** `POST /api/v1/auth/token/refresh` (public).
- **Controller:** `AuthController.refresh`.
- **Service:** `AuthServiceImpl.refresh` (`@Transactional(noRollbackFor = IdentityException.class)`).
- **Tables:** `refresh_sessions`, `user_accounts`, plus permission tables during new token issuance; `identity_audit_logs` on reuse.
- **Validations/behavior:** hash request token → lookup by hash. Not found → `401 AUTH_INVALID_REFRESH_TOKEN`. Already revoked → revokes entire family (`revokeFamily`), records `REFRESH_TOKEN_REUSE_DETECTED`, throws `401 AUTH_REFRESH_TOKEN_REUSE_DETECTED` (revocation persists due to `noRollbackFor`). Expired → marks revoked/revokedAt, saves, throws `401 AUTH_INVALID_REFRESH_TOKEN`. Account missing → 401. `assertActiveForAuth` rejects suspended/deactivated/pending. Otherwise revokes current session and issues a new token pair with same `family_id`; raw refresh token returned once.
- **Response:** `200` `AuthTokenResponse`.
- **Expiration:** refresh TTL default 7 days (`refresh-token-ttl`); expired rows remain until cleanup (no cleanup scheduler found).
- **Failure:** 400 validation; 401 invalid/reuse/account status.

### 2.8 Logout

- **API:** `POST /api/v1/auth/logout` (authenticated; requires valid access token).
- **Controller:** `AuthController.logout`; **Service:** `AuthServiceImpl.logout` (`@Transactional`).
- **Tables:** `refresh_sessions`, `identity_audit_logs`, plus Redis via `TokenRevocationService`.
- **Behavior:** computes remaining access-token TTL and writes `revocart:revoked:jti:<jti>` in Redis if TTL > 0. If body present and `revokeAllSessions=true`: revokes all unrevoked refresh sessions for user, audit `LOGOUT_ALL_SESSIONS`, returns. Else if `refreshToken` present: hash, find, check owner, mark revoked, audit `USER_LOGOUT`. If no body/empty body: only access jti is revoked and `USER_LOGOUT` is audited. No response body on success.
- **Response:** `204`.
- **Failure:** 401 if missing/invalid/expired access token; 400 if body malformed.

### 2.9 Account activation and deactivation

- Activation paths:
  - New registration: OTP verification moves `PENDING_VERIFICATION` → `ACTIVE` (`AuthServiceImpl.verifyOtp`).
  - Admin status change: `POST /api/v1/admin/users/{userId}/status` with `targetStatus=ACTIVE` (`AdminIdentityServiceImpl.updateUserStatus`). `PENDING_VERIFICATION` target is rejected (400); reactivating a `DEACTIVATED` account is rejected (409).
- Deactivation/suspension paths:
  - Admin status change to `SUSPENDED` or `DEACTIVATED`: sets status; increments `token_version`; revokes all refresh sessions for user; publishes tokenVersion; `AdminLockoutGuard` verifies at least one active ADMIN can still manage permissions after flush; writes `USER_STATUS_CHANGED` audit and outbox `UserAccountStatusChanged`. If guard fails → 409 `IDENTITY_ADMIN_LOCKOUT_PREVENTED` and transaction rollback (rejected audit written in a new transaction by `IdentityAuditRecorder`).
  - Staff offboarding Kafka event: `StaffOffboardedConsumer.onStaffEvent` deletes direct user permissions, sets `DEACTIVATED`, increments tokenVersion, revokes all refresh sessions, publishes tokenVersion, audit `STAFF_OFFBOARDED_REVOKED`, outbox status event, records `processed_events`. Only processes `eventType=StaffOffboarded` with valid `userId`; duplicate eventId+consumer group is skipped.
- Login/refresh/OTP enforce status via `assertActiveForAuth` (SUSPENDED → 403 `AUTH_ACCOUNT_SUSPENDED`; DEACTIVATED → 403 `AUTH_ACCOUNT_DEACTIVATED`; PENDING → 403 `AUTH_ACCOUNT_NOT_VERIFIED`).

### 2.10 Password change and reset

- **No authenticated password-change endpoint exists.** Only reset-by-email OTP exists.
- `POST /api/v1/auth/password-reset/request` (public):
  - Controller `AccountSecurityController.requestPasswordReset`; service `AccountSecurityServiceImpl.requestPasswordReset` (`@Transactional`).
  - Tables: `user_accounts`, `otp_challenges`.
  - Email trimmed; if user missing, suspended, or deactivated → returns generic `200 OtpRequestResponse {target, expiresAt:null, message:"If the account exists, a reset code was sent.", devCode:null}` without creating a challenge. Otherwise creates a 6-digit BCrypt-hashed OTP, target=email, channel=`EMAIL`, purpose=`PASSWORD_RESET`, expiry now+15 minutes (hard-coded, not `otp.ttl`), calls `notificationClient.sendPasswordResetOtp` (failures logged), optionally logs dev code; returns `devCode` only when `expose-code=true`.
- `POST /api/v1/auth/password-reset/confirm` (public):
  - Controller `AccountSecurityController.confirmPasswordReset`; service `AccountSecurityServiceImpl.confirmPasswordReset` (`@Transactional(noRollbackFor = IdentityException.class)`).
  - Tables: `otp_challenges`, `user_accounts`, `password_history`.
  - Validates challenge by target + `PASSWORD_RESET` + unverified, checks expiry, checks OTP BCrypt match, marks verified, finds user by email, validates password policy, checks top 5 history, writes current hash to history, sets new hash, `password_changed_at=now`, clears failed count/lock, saves. Returns `204`.
  - Missing/expired/invalid OTP → `400 AUTH_OTP_INVALID_OR_EXPIRED`; user missing → 400 `USER_NOT_FOUND`; weak/breached → 400 `IDENTITY_WEAK_PASSWORD`/`IDENTITY_BREACHED_PASSWORD`; reuse → 400 `IDENTITY_PASSWORD_REUSED`.
  - **Source-level gaps:** confirm does not increment `attempts` or check `max-attempts`; does not increment `token_version` or revoke refresh sessions after reset; does not add the new hash to `password_history`; is not covered by the identity/gateway auth rate-limit paths.
- `POST /api/v1/admin/users/{userId}/unlock` (`IDENTITY_USER_STATUS`): `AccountSecurityServiceImpl.adminUnlock` clears `failed_login_count` and `locked_until`; missing user → 404 `USER_NOT_FOUND`; returns `204`. No audit row is written.

### 2.11 User profile retrieval and update

- `GET /api/v1/users/me` — `UserController.getCurrentUser` → `UserProfileServiceImpl.getProfile` (`@Transactional(readOnly=true)`).
  - Reads `user_accounts` by JWT subject; missing → 404 `IDENTITY_USER_NOT_FOUND`.
  - Loads `user_roles` joined with role and `user_permissions` joined with permission. Returns `UserProfileResponse` with direct permissions only (not role/group effective permissions).
- `PUT /api/v1/users/me` — `UserController.updateCurrentUser` → `UserProfileServiceImpl.updateProfile` (`@Transactional`).
  - Request fields `fullName` (required, 2–150) and `phone` (optional E.164). Cannot change email.
  - Trims phone; if phone changed and exists → 409 `IDENTITY_DUPLICATE_EMAIL_OR_PHONE`; if phone blank/null and user has no email → 400 `VALIDATION_FAILED`. Saves `fullName` and `phone`; does not bump tokenVersion. Returns profile with existing roles/direct permissions.
  - Missing user → 404.

---

## 3. Complete API Documentation

Base URL through gateway: `http://localhost:8080`; direct identity: `http://localhost:8081`. Protected endpoints need `Authorization: Bearer <accessToken>`. Correlation header `X-Correlation-Id` is optional (generated if absent and returned in response).

### 3.1 API summary table

| Method | Endpoint | Purpose | Authentication | Permission |
|---|---|---|---|---|
| POST | `/api/v1/auth/register` | Register BUYER account | Public | — |
| POST | `/api/v1/auth/otp/request` | Request OTP challenge | Public | — |
| POST | `/api/v1/auth/otp/verify` | Verify OTP; activate and issue tokens | Public | — |
| POST | `/api/v1/auth/login` | Password login | Public | — |
| POST | `/api/v1/auth/token/refresh` | Rotate refresh token | Public | — |
| POST | `/api/v1/auth/logout` | Revoke access/refresh sessions | Bearer JWT | Any authenticated valid token |
| POST | `/api/v1/auth/password-reset/request` | Request password-reset OTP | Public | — |
| POST | `/api/v1/auth/password-reset/confirm` | Confirm password reset | Public | — |
| GET | `/api/v1/auth/.well-known/jwks.json` | Public JWT verification keys | Public | — |
| GET | `/api/v1/users/me` | Read own profile | Bearer JWT | Any authenticated valid token |
| PUT | `/api/v1/users/me` | Update own name/phone | Bearer JWT | Any authenticated valid token |
| POST | `/api/v1/admin/staff-users` | Create internal staff account | Bearer JWT | `IDENTITY_STAFF_CREATE` |
| PUT | `/api/v1/admin/users/{userId}/permissions` | Replace user roles/direct permissions | Bearer JWT | `IDENTITY_PERM_MANAGE` |
| POST | `/api/v1/admin/users/{userId}/status` | Change account status | Bearer JWT | `IDENTITY_USER_STATUS` |
| GET | `/api/v1/admin/roles/{roleCode}/permissions` | Read role permissions | Bearer JWT | `IDENTITY_ROLE_PERM_READ` |
| PUT | `/api/v1/admin/roles/{roleCode}/permissions` | Replace role permissions | Bearer JWT | `IDENTITY_ROLE_PERM_MANAGE` |
| POST | `/api/v1/admin/users/{userId}/unlock` | Clear login lockout | Bearer JWT | `IDENTITY_USER_STATUS` |
| GET | `/api/v1/admin/customers` | List BUYER-role customers | Bearer JWT | Any of the 7 `IDENTITY_*` permissions |
| GET | `/api/v1/admin/outbox-events/failed` | List FAILED outbox events | Bearer JWT | `IDENTITY_OUTBOX_READ` |
| GET | `/api/v1/admin/outbox-events/{eventId}` | Read outbox event detail | Bearer JWT | `IDENTITY_OUTBOX_READ` |
| POST | `/api/v1/admin/outbox-events/{eventId}/replay` | Replay FAILED outbox event | Bearer JWT | `IDENTITY_OUTBOX_REPLAY` |
| GET | `/internal/v1/identity/stats` | Internal identity counts | `X-Internal-Token` header | Shared internal token (no JWT) |

Gateway additionally requires `ROLE_ADMIN` for `/api/v1/admin/**` and routes only the listed identity paths; `/internal/**` is not routed by the gateway configuration.

### 3.2 Common failure responses

Validation error (`400`):

```json
{
  "timestamp": "2026-12-22T10:15:30Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed.",
  "path": "/api/v1/auth/register",
  "correlationId": "7f1c8a48-5d2e-4f90-a46b-6a8d3e0f9c11",
  "fieldErrors": [
    {"field": "password", "code": "Size", "message": "Password must be between 8 and 128 characters"}
  ]
}
```

Unauthorized (`401`, from Spring Security when token is absent/invalid):

```json
{
  "timestamp": "2026-12-22T10:15:30Z",
  "status": 401,
  "code": "UNAUTHORIZED",
  "message": "Authentication is required.",
  "path": "/api/v1/users/me",
  "correlationId": "7f1c8a48-5d2e-4f90-a46b-6a8d3e0f9c11",
  "fieldErrors": []
}
```

Forbidden (`403`, from security or `@PreAuthorize`):

```json
{
  "timestamp": "2026-12-22T10:15:30Z",
  "status": 403,
  "code": "FORBIDDEN",
  "message": "Access denied.",
  "path": "/api/v1/admin/customers",
  "correlationId": "7f1c8a48-5d2e-4f90-a46b-6a8d3e0f9c11",
  "fieldErrors": []
}
```

Not found (`404`): same shape with `"code": "IDENTITY_USER_NOT_FOUND"` or `"OUTBOX_EVENT_NOT_FOUND"`/`"IDENTITY_ROLE_NOT_FOUND"`, or generic `"NOT_FOUND"` for unknown URL. Rate limit (`429`): `"code": "RATE_LIMIT_EXCEEDED"`, message `"Too many requests. Try again later."`, plus `Retry-After` header. Unexpected errors are wrapped as `500 INTERNAL_ERROR` (`"An unexpected error occurred."`); malformed JSON/enum bodies are not specifically handled and reach the generic handler.

### 3.3 AuthController endpoints

#### POST `/api/v1/auth/register`

- **Headers:** `Content-Type: application/json`; optional `X-Correlation-Id`.
- **Request body:** `RegisterRequest` (`fullName`, `email`, `phone`, `password`, `requestedRole`). `requestedRole` accepts `ADMIN`/`BUYER`.
- **Request example:**

```json
{
  "fullName": "Asha Rao",
  "email": "asha.rao@example.com",
  "phone": "+919876543210",
  "password": "<at-least-12-chars-with-upper-lower-digit-symbol>",
  "requestedRole": "BUYER"
}
```

- **Success `201`:**

```json
{
  "userId": "0f5f0b3a-6f5e-4f1e-8f6a-2d8e7b6c1a10",
  "accountStatus": "PENDING_VERIFICATION",
  "roles": ["BUYER"],
  "message": "Registration initiated. Please verify your account via OTP."
}
```

- **Failures:** `400 VALIDATION_FAILED` / `IDENTITY_WEAK_PASSWORD` / `IDENTITY_BREACHED_PASSWORD`; `403 IDENTITY_INVALID_ROLE_REQUEST` (requested `ADMIN`); `409 IDENTITY_DUPLICATE_EMAIL_OR_PHONE`; `500 ROLE_NOT_FOUND` (missing role row). Failure body uses the common error shape.
- **Workflow:** controller validates DTO → `AuthServiceImpl.register` checks role/duplicates/password → saves account/history/role/OTP → audit + outbox → response. External HIBP call occurs inside the transaction via `PasswordBreachService.isBreached`.

#### POST `/api/v1/auth/otp/request`

- **Request body:** `OtpRequest {target, channel, purpose}`; `channel` = `EMAIL|SMS`, `purpose` = `REGISTRATION|LOGIN|PASSWORD_RESET`.
- **Request example:** `{"target":"asha.rao@example.com","channel":"EMAIL","purpose":"REGISTRATION"}`.
- **Success `200`:**

```json
{
  "target": "asha.rao@example.com",
  "expiresAt": "2026-12-22T10:25:30Z",
  "message": "OTP challenge generated.",
  "devCode": "<redacted-6-digit-code-or-null>"
}
```

- **Failures:** `400 VALIDATION_FAILED`; `403 AUTH_ACCOUNT_SUSPENDED` / `AUTH_ACCOUNT_DEACTIVATED`; `429 RATE_LIMIT_EXCEEDED`. Non-existent target still returns `200` and creates an orphan challenge with `user_id` null; no notification is sent.
- **Workflow:** controller → `AuthServiceImpl.requestOtp` → lookup/status checks → `createOtpChallenge` → optional notification/outbox → response. `devCode` is `null` unless `expose-code` is true.

#### POST `/api/v1/auth/otp/verify`

- **Request body:** `OtpVerifyRequest {target, purpose, otpCode, deviceInfo}`; `otpCode` must match `^\d{6}$`; `deviceInfo` optional (stored on refresh session).
- **Request example:** `{"target":"asha.rao@example.com","purpose":"REGISTRATION","otpCode":"123456","deviceInfo":"web"}`.
- **Success `200` (`AuthTokenResponse`):**

```json
{
  "accessToken": "<redacted-jwt>",
  "refreshToken": "<redacted-opaque-token>",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "user": {
    "userId": "0f5f0b3a-6f5e-4f1e-8f6a-2d8e7b6c1a10",
    "roles": ["BUYER"],
    "isInternalStaff": false
  }
}
```

- **Failures:** `400 VALIDATION_FAILED`; `400 AUTH_OTP_INVALID_OR_EXPIRED` (missing/expired/attempts/invalid code/user missing); `403 AUTH_ACCOUNT_SUSPENDED` / `AUTH_ACCOUNT_DEACTIVATED` / `AUTH_ACCOUNT_NOT_VERIFIED`; `429 RATE_LIMIT_EXCEEDED`.
- **Workflow:** controller → `verifyOtp` → latest challenge lookup/expiry/attempts/BCrypt check → mark verified → find user/activate if pending → audit → `issueTokenBundle` (loads roles, effective permissions, JWT, refresh session, Redis tokenVersion).

#### POST `/api/v1/auth/login`

- **Request body:** `LoginRequest {identifier, password, deviceInfo}`.
- **Request example:** `{"identifier":"buyer@example.com","password":"<password>","deviceInfo":"web"}`.
- **Success `200`:** same `AuthTokenResponse` shape as OTP verify; `user.roles` is sorted distinct role codes from `user_roles`.
- **Failures:** `400 VALIDATION_FAILED`; `401 AUTH_INVALID_CREDENTIALS`; `403 AUTH_ACCOUNT_SUSPENDED` / `AUTH_ACCOUNT_DEACTIVATED` / `AUTH_ACCOUNT_NOT_VERIFIED`; `423 AUTH_ACCOUNT_LOCKED`; `429 RATE_LIMIT_EXCEEDED`.
- **Workflow:** controller → `login` → lookup identifier → lock check → BCrypt verify (failed counter write rolls back with exception; see 2.4) → reset counters → status check → audit → `issueTokenBundle`.

#### POST `/api/v1/auth/token/refresh`

- **Request body:** `RefreshTokenRequest {refreshToken, deviceInfo}`.
- **Request example:** `{"refreshToken":"<opaque-refresh-token>","deviceInfo":"web"}`.
- **Success `200`:** same `AuthTokenResponse` with a new access token and new refresh token; old session row is revoked.
- **Failures:** `400 VALIDATION_FAILED`; `401 AUTH_INVALID_REFRESH_TOKEN`; `401 AUTH_REFRESH_TOKEN_REUSE_DETECTED` (and family revoked); account status 403 codes.
- **Workflow:** controller → `refresh` → SHA-256 lookup → revoked/expiry/status checks → revoke old session → `issueTokenBundle` with same `family_id`.

#### POST `/api/v1/auth/logout`

- **Headers:** `Authorization: Bearer <token>`; body is optional `LogoutRequest {refreshToken, revokeAllSessions}`.
- **Request example:** `{"refreshToken":"<opaque-refresh-token>","revokeAllSessions":false}`.
- **Success `204`:** empty body.
- **Failures:** `401 UNAUTHORIZED` (missing/invalid token); `400 VALIDATION_FAILED` for malformed body (body itself has no validation annotations).
- **Workflow:** controller reads subject/jti/expiry from JWT → `logout` → Redis jti revoke → optional refresh session(s) revoke → audit.

#### POST `/api/v1/auth/password-reset/request`

- **Request body:** `PasswordResetRequest {email}`; email required/valid.
- **Request example:** `{"email":"buyer@example.com"}`.
- **Success `200` (`OtpRequestResponse`):**

```json
{
  "target": "buyer@example.com",
  "expiresAt": "2026-12-22T10:30:30Z",
  "message": "If the account exists, a reset code was sent.",
  "devCode": "<redacted-6-digit-code-or-null>"
}
```

- **Failures:** `400 VALIDATION_FAILED`; notification errors are swallowed and still return 200. Missing/suspended/deactivated accounts get the generic 200 with `expiresAt:null` and `devCode:null`.
- **Workflow:** controller → `AccountSecurityServiceImpl.requestPasswordReset` → user lookup → create 15-minute `PASSWORD_RESET` OTP → notification HTTP call → response.

#### POST `/api/v1/auth/password-reset/confirm`

- **Request body:** `PasswordResetConfirmRequest {target, otpCode, newPassword}`; target non-blank; otpCode non-blank (no 6-digit pattern here); newPassword 12–128.
- **Request example:** `{"target":"buyer@example.com","otpCode":"123456","newPassword":"<new-strong-password>"}`.
- **Success `204`:** empty body.
- **Failures:** `400 VALIDATION_FAILED`; `400 AUTH_OTP_INVALID_OR_EXPIRED`; `400 IDENTITY_WEAK_PASSWORD` / `IDENTITY_BREACHED_PASSWORD`; `400 IDENTITY_PASSWORD_REUSED`; `400 USER_NOT_FOUND`. No rate-limit rule covers this path.
- **Workflow:** controller → `confirmPasswordReset` → challenge lookup/expiry/BCrypt → mark verified → user lookup → policy/history → save history and new hash → 204. See 2.10 for token-version/session/history gaps.

#### GET `/api/v1/auth/.well-known/jwks.json`

- **Headers:** none. **Parameters/body:** none.
- **Success `200`:** JWK set from `JwtTokenProvider.getJwkSetJson()` (public key only). Representative structure (values redacted):

```json
{
  "keys": [
    {
      "kty": "RSA",
      "e": "<redacted-base64url-exponent>",
      "use": "sig",
      "kid": "revocart-identity-key-1",
      "alg": "RS256",
      "n": "<redacted-base64url-modulus>"
    }
  ]
}
```

- **Failures:** none from the controller; server/JSON errors use generic error handling. **Workflow:** `JwksController.getJwkSet` → `JwtTokenProvider.getJwkSetJson()`.

### 3.4 UserController endpoints

#### GET `/api/v1/users/me`

- **Headers:** `Authorization: Bearer <token>`.
- **Success `200` (`UserProfileResponse`):**

```json
{
  "userId": "0f5f0b3a-6f5e-4f1e-8f6a-2d8e7b6c1a10",
  "fullName": "Asha Rao",
  "email": "asha.rao@example.com",
  "phone": "+919876543210",
  "accountStatus": "ACTIVE",
  "isInternalStaff": false,
  "roles": ["BUYER"],
  "permissions": [
    {"code": "SUPPORT_READ", "locationScope": null}
  ],
  "createdAt": "2026-12-22T09:00:00Z"
}
```

`permissions` here is the user's **direct** `user_permissions` rows only; role-derived and group-derived permissions are not shown in this response.

- **Failures:** `401 UNAUTHORIZED`; `404 IDENTITY_USER_NOT_FOUND` (token subject no longer exists).
- **Workflow:** `UserController` extracts subject from JWT → `UserProfileServiceImpl.getProfile` → `UserAccountRepository.findById`, `UserRoleRepository.findByUserIdWithRole`, `UserPermissionRepository.findByUserIdWithPermission` → `IdentityMapper.toUserProfileResponse`.

#### PUT `/api/v1/users/me`

- **Request body:** `UpdateProfileRequest {fullName, phone}`; fullName required 2–150; phone optional E.164 pattern.
- **Request example:** `{"fullName":"Asha Rao","phone":"+919876543210"}`.
- **Success `200`:** same `UserProfileResponse` shape after update.
- **Failures:** `400 VALIDATION_FAILED`; `401 UNAUTHORIZED`; `404 IDENTITY_USER_NOT_FOUND`; `409 IDENTITY_DUPLICATE_EMAIL_OR_PHONE`; `400 VALIDATION_FAILED` when phone is removed and no email exists.
- **Workflow:** controller → `updateProfile` → find user → phone uniqueness/contact rule checks → save `fullName`/`phone` → reload roles/direct permissions → map response. Does not change email, tokenVersion, or sessions.

### 3.5 AccountSecurityController admin unlocking

#### POST `/api/v1/admin/users/{userId}/unlock`

- **Path parameter:** `userId` UUID. **Headers:** Bearer JWT. **Body:** none.
- **Success `204`:** empty body.
- **Failures:** `400 VALIDATION_FAILED` (bad UUID parameter → type mismatch handled as 400); `401 UNAUTHORIZED`; `403 FORBIDDEN`; `404 USER_NOT_FOUND`.
- **Workflow:** controller `adminUnlock` → `AccountSecurityServiceImpl.adminUnlock` → find user → reset `failed_login_count`/`locked_until` → 204. No audit record.

### 3.6 AdminController endpoints

All require valid bearer JWT and an authority from `SecurityConfig`'s `/api/v1/admin/**` rule; each method additionally has `@PreAuthorize`. Gateway requires `ROLE_ADMIN` for these paths.

#### POST `/api/v1/admin/staff-users`

- **Request body:** `CreateStaffUserRequest {fullName, email, phone, temporaryPassword, permissions:[{permissionCode, locationScope}]}`; fullName 2–150, email required/valid, phone optional E.164, temporaryPassword 8–128, permissions list optional with `@Valid` items (permissionCode non-blank).
- **Request example:**

```json
{
  "fullName": "Ravi Kumar",
  "email": "ravi.kumar@example.com",
  "phone": "+919876543211",
  "temporaryPassword": "<8-to-128-char-password>",
  "permissions": [
    {"permissionCode": "SUPPORT_READ", "locationScope": null}
  ]
}
```

- **Success `201`:** `UserProfileResponse` with `accountStatus: "ACTIVE"`, `isInternalStaff: true`, roles `[]` (no role is assigned by this endpoint), and the direct grants just created.
- **Failures:** `400 VALIDATION_FAILED`; `400 PERMISSION_NOT_FOUND`; `401 UNAUTHORIZED`; `403 FORBIDDEN` (needs `IDENTITY_STAFF_CREATE`); `409 IDENTITY_DUPLICATE_EMAIL_OR_PHONE`; `500 ROLE_NOT_FOUND` not applicable here.
- **Workflow:** controller passes admin subject → `AdminIdentityServiceImpl.createStaffUser` normalizes contacts, checks duplicates, BCrypt-hashes temporary password, saves ACTIVE internal staff, grants direct permissions via `grantPermissions`, writes audit `STAFF_USER_CREATED`, enqueues outbox `UserAccountRegistered`, returns mapped profile. No password complexity/breach policy check and no password history.

#### PUT `/api/v1/admin/users/{userId}/permissions`

- **Path parameter:** `userId` UUID. **Request body:** `UpdateUserPermissionsRequest {roles:[ADMIN|BUYER,...], permissions:[{permissionCode, locationScope},...]}`; `roles` must be non-empty; `permissions` optional.
- **Request example:**

```json
{
  "roles": ["BUYER"],
  "permissions": [
    {"permissionCode": "SUPPORT_READ", "locationScope": null}
  ]
}
```

- **Success `200`:** `UserProfileResponse` for target after updates.
- **Failures:** `400 VALIDATION_FAILED`; `400 ROLE_NOT_FOUND`; `400 PERMISSION_NOT_FOUND`; `401 UNAUTHORIZED`; `403 FORBIDDEN` (needs `IDENTITY_PERM_MANAGE`); `404 IDENTITY_USER_NOT_FOUND`; `409 IDENTITY_ADMIN_LOCKOUT_PREVENTED`.
- **Workflow:** controller → `updateUserPermissions` → advisory lock (`pg_advisory_xact_lock(524356002)`) → delete existing `user_roles`, insert distinct requested roles, delete existing direct `user_permissions`, insert grants, flush, check `AdminLockoutGuard.activeAdministratorCanManagePermissions()`; if fails, write rejected audit in new transaction and throw 409; otherwise increment target `token_version`, revoke all target refresh sessions, publish tokenVersion to Redis, audit `USER_PERMISSIONS_UPDATED`, enqueue outbox `UserPermissionsChanged`, return profile. Does not invalidate the Redis `perm:effective:<userId>` cache directly.

#### POST `/api/v1/admin/users/{userId}/status`

- **Path parameter:** `userId` UUID. **Request body:** `UpdateUserStatusRequest {targetStatus, reason}`; targetStatus one of `PENDING_VERIFICATION|ACTIVE|SUSPENDED|DEACTIVATED`; reason required, max 500.
- **Request example:** `{"targetStatus":"SUSPENDED","reason":"Policy investigation"}`.
- **Success `200`:** `UserProfileResponse` with new `accountStatus`.
- **Failures:** `400 VALIDATION_FAILED`; `400 IDENTITY_INVALID_STATE_TRANSITION` (target PENDING_VERIFICATION); `401 UNAUTHORIZED`; `403 FORBIDDEN` (needs `IDENTITY_USER_STATUS`); `404 IDENTITY_USER_NOT_FOUND`; `409 IDENTITY_INVALID_STATE_TRANSITION` (reactivating DEACTIVATED) / `IDENTITY_ADMIN_LOCKOUT_PREVENTED`.
- **Workflow:** controller → `updateUserStatus` → advisory lock → load user → transition checks → set status; if target SUSPENDED/DEACTIVATED increment tokenVersion, revoke sessions, publish tokenVersion; `saveAndFlush`; re-run lockout guard if access was removed; audit `USER_STATUS_CHANGED`; outbox `UserAccountStatusChanged`; return profile.

#### GET `/api/v1/admin/roles/{roleCode}/permissions`

- **Path parameter:** `roleCode` (`ADMIN` or `BUYER`; invalid value maps to `MethodArgumentTypeMismatchException` → 400).
- **Success `200`:**

```json
{
  "role": "ADMIN",
  "permissions": ["ANALYTICS_FINANCE_READ", "ANALYTICS_INVENTORY_READ"]
}
```

(The real seeded ADMIN list contains all 42 permission codes, sorted; the example shows the shape.)
- **Failures:** `400 VALIDATION_FAILED` (invalid role enum); `401 UNAUTHORIZED`; `403 FORBIDDEN` (needs `IDENTITY_ROLE_PERM_READ`); `404 IDENTITY_ROLE_NOT_FOUND`.
- **Workflow:** controller path enum → `RolePermissionServiceImpl.getPermissions` → `RoleRepository.findByCode` → `RolePermissionRepository.findByRoleIdWithPermission` → distinct sorted codes → response.

#### PUT `/api/v1/admin/roles/{roleCode}/permissions`

- **Path parameter:** `roleCode` (`ADMIN`/`BUYER`). **Request body:** `UpdateRolePermissionsRequest {permissions:[non-blank codes]}`; list required, codes non-blank.
- **Request example:** `{"permissions":["IDENTITY_STAFF_CREATE","IDENTITY_ROLE_PERM_READ"]}`.
- **Success `200`:** `RolePermissionsResponse {role, permissions}` with sorted unique codes.
- **Failures:** `400 VALIDATION_FAILED`; `400 PERMISSION_NOT_FOUND` (unknown codes); `401 UNAUTHORIZED`; `403 FORBIDDEN` (needs `IDENTITY_ROLE_PERM_MANAGE`); `404 IDENTITY_ROLE_NOT_FOUND`; `409 IDENTITY_ADMIN_LOCKOUT_PREVENTED`.
- **Workflow:** controller → `replacePermissions` → advisory lock → validate role/codes → delete `role_permissions` for role → insert mappings → flush → lockout guard (active ADMIN must still hold `IDENTITY_ROLE_PERM_MANAGE` via role or direct grant) → if fail audit rejected + 409; else bulk increment tokenVersion for all users with role, revoke all refresh sessions for role, publish tokenVersion for each, audit `ROLE_PERMISSIONS_UPDATED`, log, return sorted codes. Does not invalidate `perm:effective` Redis cache.

### 3.7 AdminCustomerController endpoint

#### GET `/api/v1/admin/customers`

- **Query parameters:** `query` optional (name/email/phone substring), `status` optional (stored uppercase account status), `page` default `0` (clamped ≥ 0), `size` default `20` (clamped 1–100). No Bean Validation; invalid non-integer values reach `MethodArgumentTypeMismatchException` → 400.
- **Success `200` (`CustomerPage`):**

```json
{
  "content": [
    {
      "userId": "0f5f0b3a-6f5e-4f1e-8f6a-2d8e7b6c1a10",
      "fullName": "Asha Rao",
      "email": "asha.rao@example.com",
      "phone": "+919876543210",
      "accountStatus": "ACTIVE",
      "internalStaff": false,
      "createdAt": "2026-12-22T09:00:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

- **Failures:** `400 VALIDATION_FAILED` (bad enum/integer query parameter); `401 UNAUTHORIZED`; `403 FORBIDDEN` (gateway `ROLE_ADMIN`; identity URL rule and method rule allow any of the 7 `IDENTITY_*` permissions).
- **Workflow:** controller → `AdminCustomerService.listCustomers` → raw `JdbcTemplate` count and page query joining `user_accounts` → `user_roles` → `roles r.code='BUYER'`, with distinct and ordering by `created_at DESC`; returns only customers having the BUYER role.

### 3.8 AdminOutboxController endpoints

All three require `IDENTITY_OUTBOX_READ` or `IDENTITY_OUTBOX_REPLAY` via method `@PreAuthorize` plus the URL admin gate. Responses use `OutboxEventSummaryResponse` / `OutboxEventDetailResponse` / `OutboxReplayResponse`.

#### GET `/api/v1/admin/outbox-events/failed`

- **Query parameters:** `eventType`, `topic`, `aggregateId`, `failedFrom` (Instant), `failedTo` (Instant), plus Spring `Pageable` (`page`, `size` default 20, `sort`).
- **Success `200`:** Spring Data `Page<OutboxEventSummaryResponse>`. Item shape:

```json
{
  "eventId": "8a2f9e8c-3d7b-4f2a-9c6d-1f2e3a4b5c6d",
  "aggregateId": "0f5f0b3a-6f5e-4f1e-8f6a-2d8e7b6c1a10",
  "eventType": "UserAccountStatusChanged",
  "topic": "revocart.identity.account-status.v1",
  "retryCount": 5,
  "createdAt": "2026-12-22T09:10:00Z",
  "failedAt": "2026-12-22T09:12:00Z",
  "lastError": "TimeoutException: publish timeout"
}
```

The page wrapper is framework-generated with `content` and page metadata (e.g. `totalElements`, `totalPages`, `number`, `size`, `first`, `last`).
- **Failures:** `400 VALIDATION_FAILED` (bad Instant/enum parameter); `401 UNAUTHORIZED`; `403 FORBIDDEN`.
- **Workflow:** controller → `OutboxAdminService.listFailedEvents` builds a JPA `Specification` filtering `status=FAILED` and optional fields → `OutboxEventRepository.findAll(spec, pageable)` → maps to summary.

#### GET `/api/v1/admin/outbox-events/{eventId}`

- **Path parameter:** `eventId` UUID. **Success `200`:**

```json
{
  "eventId": "8a2f9e8c-3d7b-4f2a-9c6d-1f2e3a4b5c6d",
  "aggregateId": "0f5f0b3a-6f5e-4f1e-8f6a-2d8e7b6c1a10",
  "eventType": "UserAccountStatusChanged",
  "topic": "revocart.identity.account-status.v1",
  "payload": "<EventEnvelope JSON string>",
  "status": "FAILED",
  "retryCount": 5,
  "createdAt": "2026-12-22T09:10:00Z",
  "failedAt": "2026-12-22T09:12:00Z",
  "publishedAt": null,
  "nextRetryAt": null,
  "lastError": "TimeoutException: publish timeout"
}
```

- **Failures:** `400 VALIDATION_FAILED` (bad UUID); `401 UNAUTHORIZED`; `403 FORBIDDEN`; `404 OUTBOX_EVENT_NOT_FOUND`.
- **Workflow:** controller → `getFailedEvent` → `findById` (any status; method name is historical) → map detail.

#### POST `/api/v1/admin/outbox-events/{eventId}/replay`

- **Path parameter:** `eventId` UUID. **Request body:** optional `OutboxReplayRequest {reason}`.
- **Request example:** `{"reason":"Kafka recovered"}`.
- **Success `200`:**

```json
{
  "eventId": "8a2f9e8c-3d7b-4f2a-9c6d-1f2e3a4b5c6d",
  "previousStatus": "FAILED",
  "newStatus": "PENDING",
  "outcome": "SUCCESS",
  "replayedAt": "2026-12-22T09:20:00Z"
}
```

- **Failures:** `400 VALIDATION_FAILED`; `401 UNAUTHORIZED`; `403 FORBIDDEN` (needs `IDENTITY_OUTBOX_REPLAY`); `404 OUTBOX_EVENT_NOT_FOUND`; `409 OUTBOX_EVENT_NOT_REPLAYABLE` (status is not FAILED).
- **Workflow:** controller → `replayFailedEvent` → pessimistic lock `findByIdForUpdate` → check FAILED → set `PENDING`, retryCount 0, clear nextRetryAt/lastError/publishedAt → save → insert `outbox_replay_audit` row (outcome `SUCCESS`, reason, actor, correlation) → response. The outbox relay later publishes it.

### 3.9 InternalIdentityController endpoint

#### GET `/internal/v1/identity/stats`

- **Headers:** `X-Internal-Token: <shared internal token>` (optional header; missing/invalid → 403).
- **Success `200`:**

```json
{
  "totalUsers": 12,
  "buyers": 10,
  "admins": 2,
  "activeAccounts": 11
}
```

- **Failures:** `403` with code `REQUEST_REJECTED` and message `"Internal service token is invalid."` (thrown as `ResponseStatusException` and handled by `GlobalExceptionHandler`); no JWT authentication is required.
- **Workflow:** controller constant-time compares token (`MessageDigest.isEqual`) against `revocart.internal.token` (default `revocart-local-internal-token`) → `AdminCustomerService.stats` runs four `JdbcTemplate` count queries (total users, distinct BUYER-role users, distinct ADMIN-role users, ACTIVE accounts) → map response. Consumed by reporting service via `ReportingService.customers()`.

---

## 4. Roles and Permissions Audit

### 4.1 Roles

Public roles are a Java enum `PublicRole {ADMIN, BUYER}` (`security/PublicRole.java`) and DB rows seeded by Flyway. V8 removes `PARTNER`.

| Role Code | Role Name | Description | Source |
|---|---|---|---|
| `ADMIN` | RevoCart platform administrator | Seeded `RevoCart platform administrator`; V8 keeps it; V11 grants all permissions. | `V3__seed_public_roles_and_base_permissions.sql` (id `10000000-0000-0000-0000-000000000001`), `V8__consolidate_public_roles.sql`, `V11__grant_admin_all_permissions.sql` |
| `BUYER` | Customer | Seeded description `Customer purchasing NEW or REFURBISHED products and booking repairs`; V8 updates to `Customer purchasing products and selling used mobiles to RevoCart`; no default permissions. | `V3` (id `...0002`), `V8` |

`PARTNER` (`...0003`) was seeded in V3, migrated to `BUYER` and deleted in V8; it is no longer valid in the enum or `chk_role_code`.

### 4.2 Permissions

All 42 rows are inserted by Flyway and are static seed data; they are not created from Java annotations. `permissions` rows have `module_scope`. The table below lists every seeded permission code.

| Permission Code | Description | Module | Source |
|---|---|---|---|
| `IDENTITY_STAFF_CREATE` | Provision internal staff user accounts | M01 | V3 |
| `IDENTITY_PERM_MANAGE` | Manage user roles and fine-grained permissions | M01 | V3 |
| `IDENTITY_USER_STATUS` | Activate, suspend, or deactivate accounts | M01 | V3 |
| `PARTNER_APPROVE` | Review KYC and approve/suspend partners | M02 (retired) | V3 |
| `PROCUREMENT_CREATE` | Create procurement purchase orders | M02 (retired) | V3 |
| `WAREHOUSE_RECEIVE` | Record warehouse goods receipts | M02 (retired) | V3 |
| `CATALOG_WRITE` | Create and update catalog products | M03 | V3 |
| `CATALOG_PUBLISH` | Publish approved catalog products | M03 | V3 |
| `SEARCH_ADMIN` | Trigger search index rebuilds | M03 | V3 |
| `INVENTORY_ADJUST` | Adjust stock levels and damage write-offs | M04 | V3 |
| `INVENTORY_TRANSFER` | Transfer stock across locations | M04 | V3 |
| `REFURB_INTAKE` | Record USED device intake | M04 | V3 |
| `REFURB_TECH` | Perform refurbishment diagnostics and tasks | M04 | V3 |
| `QUALITY_APPROVE` | Approve or reject refurbished quality checks | M04 | V3 |
| `PRICING_WRITE` | Manage retail pricing rules | M05 | V3 |
| `PROMO_WRITE` | Manage promotions and coupons | M05 | V3 |
| `ORDER_READ` | Read buyer orders | M06 | V3 |
| `ORDER_CANCEL` | Cancel orders administratively | M06 | V3 |
| `RETURN_APPROVE` | Approve buyer returns and exchanges | M06 | V3 |
| `PAYMENT_READ` | Read payment transactions | M07 | V3 |
| `PAYMENT_REFUND` | Initiate refunds | M07 | V3 |
| `PAYMENT_RECONCILE` | Reconcile uncertain gateway payments | M07 | V3 |
| `PAYOUT_EXECUTE` | Record and execute partner payouts | M07 | V3 |
| `STORE_MANAGE` | Manage RevoCart store profiles | M08 | V3 |
| `WORKFORCE_MANAGE` | Manage internal workforce profiles | M08 | V3 |
| `WORKFORCE_SCHEDULE` | Manage workforce shifts and schedules | M08 | V3 |
| `REPAIR_ASSIGN` | Assign technicians to repair jobs | M08 | V3 |
| `REPAIR_DIAGNOSE` | Submit repair diagnosis and estimates | M08 | V3 |
| `REPAIR_QC` | Verify repair quality checks | M08 | V3 |
| `SUPPORT_READ` | View assigned support tickets | M09 | V3 |
| `SUPPORT_ESCALATE` | Escalate support tickets | M09 | V3 |
| `ANALYTICS_SALES_READ` | Read sales analytics | M10 | V3 |
| `ANALYTICS_INVENTORY_READ` | Read inventory analytics | M10 | V3 |
| `ANALYTICS_REPAIR_READ` | Read repair operational analytics | M10 | V3 |
| `ANALYTICS_SUPPORT_READ` | Read customer support analytics | M10 | V3 |
| `ANALYTICS_FINANCE_READ` | Read partner settlement and financial reports | M10 | V3 |
| `REPORT_EXPORT` | Request asynchronous report exports | M10 | V3 |
| `REPORT_READ` | Download generated report exports | M10 | V3 |
| `IDENTITY_ROLE_PERM_READ` | Read role-permission mappings | M01 | V5 |
| `IDENTITY_ROLE_PERM_MANAGE` | Manage role-permission mappings | M01 | V5 |
| `IDENTITY_OUTBOX_READ` | Read failed transactional outbox events | M01 | V7 |
| `IDENTITY_OUTBOX_REPLAY` | Replay failed transactional outbox events | M01 | V7 |

### 4.3 Role-Permission Mapping

| Role | Permission | How Assigned |
|---|---|---|
| `ADMIN` | All 42 permissions listed above | V5 grants 5 (`IDENTITY_STAFF_CREATE`, `IDENTITY_PERM_MANAGE`, `IDENTITY_USER_STATUS`, `IDENTITY_ROLE_PERM_READ`, `IDENTITY_ROLE_PERM_MANAGE`); V7 adds 2 (`IDENTITY_OUTBOX_READ`, `IDENTITY_OUTBOX_REPLAY`); V11 grants every row in `permissions` to ADMIN. Current final DB state: ADMIN has all 42, including retired M02 codes. |
| `BUYER` | None | No `role_permissions` rows seeded for BUYER (V5/V7 only target ADMIN id `...0001`; V11 only ADMIN). `RolePermissionSeedTest.buyerHasNoIdentityDefaultPermissions` asserts empty. |
| `ADMIN` (via user direct grants) | Any subset | `user_permissions` written by `AdminIdentityServiceImpl.createStaffUser` / `updateUserPermissions`; effective permissions union includes these even without a role mapping. |
| `ADMIN` (via group) | All permissions current at bootstrap time | `PermissionGroupServiceImpl.ensureSuperAdminGroup` creates/updates `SUPER_ADMIN` group and assigns all rows in `permissions`; `AdminBootstrapService` assigns that group to the bootstrap admin in `user_permission_groups`. Only invoked by the bootstrap command. |

### 4.4 Endpoint authorization matrix

| Endpoint | Required Role/Permission | Enforcement Location |
|---|---|---|
| `POST /api/v1/auth/register` | Public | `SecurityConfig` permitAll |
| `POST /api/v1/auth/otp/request` | Public + auth rate limit | `SecurityConfig` permitAll; `AuthRateLimitFilter` via `RateLimitConfig`; gateway route permitAll + gateway `auth-otp` rate limit |
| `POST /api/v1/auth/otp/verify` | Public + auth rate limit | Same as above |
| `POST /api/v1/auth/login` | Public + auth rate limit | `SecurityConfig` permitAll; `AuthRateLimitFilter`; gateway `auth-login` rate limit |
| `POST /api/v1/auth/token/refresh` | Public | `SecurityConfig` permitAll |
| `POST /api/v1/auth/logout` | Authenticated (any valid JWT) | `SecurityConfig` `.requestMatchers("/api/v1/auth/logout").authenticated()` |
| `POST /api/v1/auth/password-reset/request` | Public | `SecurityConfig` permitAll (no identity rate limit; no gateway auth policy path match) |
| `POST /api/v1/auth/password-reset/confirm` | Public | `SecurityConfig` permitAll (no identity rate limit) |
| `GET /api/v1/auth/.well-known/jwks.json` | Public | `SecurityConfig` permitAll |
| `GET /api/v1/users/me` | Authenticated | `SecurityConfig` anyRequest authenticated |
| `PUT /api/v1/users/me` | Authenticated | Same |
| `POST /api/v1/admin/staff-users` | ADMIN role (gateway); any of 7 identity permissions at URL; `IDENTITY_STAFF_CREATE` at method | Gateway `hasRole("ADMIN")`; `SecurityConfig` URL matcher; `AdminController` `@PreAuthorize` |
| `PUT /api/v1/admin/users/{userId}/permissions` | ADMIN role (gateway); URL any-of-7; `IDENTITY_PERM_MANAGE` method | Same |
| `POST /api/v1/admin/users/{userId}/status` | ADMIN role (gateway); URL any-of-7; `IDENTITY_USER_STATUS` method | Same |
| `GET /api/v1/admin/roles/{roleCode}/permissions` | ADMIN role (gateway); URL any-of-7; `IDENTITY_ROLE_PERM_READ` method | Same |
| `PUT /api/v1/admin/roles/{roleCode}/permissions` | ADMIN role (gateway); URL any-of-7; `IDENTITY_ROLE_PERM_MANAGE` method | Same |
| `POST /api/v1/admin/users/{userId}/unlock` | ADMIN role (gateway); URL any-of-7; `IDENTITY_USER_STATUS` method | `SecurityConfig`; `AccountSecurityController` `@PreAuthorize` |
| `GET /api/v1/admin/customers` | ADMIN role (gateway); any of 7 identity permissions | `SecurityConfig` URL matcher; `AdminCustomerController` `@PreAuthorize` (same list) |
| `GET /api/v1/admin/outbox-events/failed` | ADMIN role (gateway); URL any-of-7; `IDENTITY_OUTBOX_READ` method | `SecurityConfig`; `AdminOutboxController` `@PreAuthorize` |
| `GET /api/v1/admin/outbox-events/{eventId}` | ADMIN role (gateway); URL any-of-7; `IDENTITY_OUTBOX_READ` method | Same |
| `POST /api/v1/admin/outbox-events/{eventId}/replay` | ADMIN role (gateway); URL any-of-7; `IDENTITY_OUTBOX_REPLAY` method | Same |
| `GET /internal/v1/identity/stats` | Shared `X-Internal-Token` (no JWT) | `SecurityConfig` permitAll for `/internal/**`; `InternalIdentityController.verifyInternalToken` |

### 4.5 Authorization findings

- **Two enforcement layers in M01:** URL rule `/api/v1/admin/**` requires *any* of the 7 `IDENTITY_*` permissions, then each method requires a *specific* permission. `AdminCustomerController` repeats the exact URL list at method level, which is redundant with the URL matcher. The URL matcher also means an admin with only `IDENTITY_STAFF_CREATE` passes the URL gate and is then rejected by method `@PreAuthorize` for other endpoints.
- **Role vs permission mismatch for buyer endpoints:** buyer-only endpoints in peer services use `hasRole('BUYER')`; admin endpoints use permission codes. `ADMIN` receives all permission codes via V11 but no service grants fine-grained per-action checks except identity methods; other services mostly use one `hasAnyAuthority(...)` group per controller/class. This makes many individual permission codes operationally equivalent (for example all M09 codes are always checked as the same group).
- **Permission groups are not wired to APIs:** `PermissionGroupService` has create/get/list/update/delete/assign APIs, but no controller exposes them; only bootstrap uses `ensureSuperAdminGroup`/`listGroups`/`assignGroupToUser`, and `AuthServiceImpl` uses `effectivePermissions`. `isSuperAdmin` has no production caller. `AdminLockoutGuard` SQL does not count group-derived permissions.
- **Effective-permission cache invalidation is incomplete:** `PermissionGroupServiceImpl.effectivePermissions` caches `perm:effective:<userId>` for 300s in Redis, but `AdminIdentityServiceImpl.updateUserPermissions` and `RolePermissionServiceImpl.replacePermissions` do not invalidate that key. Token version/session revocation still invalidates existing tokens, but a new login can read stale effective permissions until cache expiry.
- **Unused permissions:** `PARTNER_APPROVE`, `PROCUREMENT_CREATE`, `WAREHOUSE_RECEIVE` belong to retired M02 and have zero references outside M01 after V8. `SUPER_ADMIN` is a permission group code, not a public role; it is not in `roles`.
- **Identity-only permission names are not used by peers:** all `IDENTITY_*` codes have zero references outside M01 (expected; identity admin APIs are M01-owned). All M03–M10 codes have external references in their owning services.

---

## 5. Seed Data and Initial Database Setup

### 5.1 Seed mechanisms found

- **Flyway migrations only** for SQL seed data (`src/main/resources/db/migration/V1`–`V12`). No `data.sql`, `schema.sql`, or SQL seed scripts elsewhere in M01.
- **Java bootstrap:** `AdminBootstrapRunner` (`ApplicationRunner`) runs only when `--bootstrap-admin` is present; it calls `AdminBootstrapService.bootstrap` and exits when `revocart.identity.bootstrap.exit-on-complete` is true (default true). Normal startup does not create users or groups.
- **Runtime bootstrap helper:** `PermissionGroupServiceImpl.ensureSuperAdminGroup()` is called only from `AdminBootstrapService.bootstrap`; there is no `@PostConstruct` or `CommandLineRunner` that calls it on ordinary starts.
- **No other `CommandLineRunner`, `ApplicationRunner`, `@PostConstruct`, `DataInitializer`** was found in M01 main source.

### 5.2 Seed data inventory

| Table | Seed Data | Seed Source | When Created | Purpose |
|---|---|---|---|---|
| `roles` | `ADMIN` and `BUYER` final rows (plus `PARTNER` inserted in V3 then removed in V8) | V3, V8 | Flyway migration | Public role catalog. Fixed UUIDs `10000000-0000-0000-0000-000000000001` (`ADMIN`), `...0002` (`BUYER`); `...0003` retired. |
| `permissions` | 42 permission rows (ids `20000000-...0001` to `...0042`) | V3 (1–38), V5 (39–40), V7 (41–42) | Flyway migration | Module-scoped permission catalog used in JWT and `@PreAuthorize`. |
| `role_permissions` | ADMIN gets 5 identity permissions in V5, 2 outbox permissions in V7, then all 42 permissions in V11. BUYER gets none. | V5, V7, V11 | Flyway migration | Default role-to-permission mapping. |
| `user_accounts` | No default user row | — | — | First admin is created by operator bootstrap command (not seed migration). |
| `user_roles` | No default user role row except V8 migration of any existing PARTNER assignments to BUYER | V8 | Flyway migration (only if legacy rows exist) | Migrates retired role assignments. |
| `permission_groups`, `group_permissions`, `user_permission_groups` | No Flyway seed rows. At bootstrap runtime, `SUPER_ADMIN` group is created and given every current permission; bootstrap admin is added as a member. | V9 (DDL); `PermissionGroupServiceImpl.ensureSuperAdminGroup` / `AdminBootstrapService.bootstrap` (runtime) | Only when `--bootstrap-admin` runs | Super Admin privilege via group; no public role added. |
| `password_history` | No seed rows | V10 DDL | — | Runtime password history. |
| `refresh_sessions`, `otp_challenges`, `identity_audit_logs`, `outbox_events`, `processed_events`, `outbox_replay_audit`, `password_history` | No seed rows | V2/V6/V7/V10 DDL | Runtime | Operational/business data created by API calls and events. |
| `outbox_replay_audit` | No seed rows | V7 DDL | Runtime | Replay audit trail. |

No actual passwords, JWT keys, or credentials are stored in seed data or documented here. Bootstrap credentials come from `REVOCART_BOOTSTRAP_ADMIN_EMAIL`, `REVOCART_BOOTSTRAP_ADMIN_PASSWORD`, `REVOCART_BOOTSTRAP_ADMIN_FULL_NAME` environment variables. The bootstrap user's password hash and audit row are written at runtime; never use real values in examples.

### 5.3 Idempotency and repeated startup behavior

- Flyway tracks applied versions in `flyway_schema_history`; each V1–V12 script runs once. V3's plain `INSERT` is therefore assumed to run only once; V5/V7 have `ON CONFLICT (code) DO NOTHING` / `ON CONFLICT (role_id, permission_id) DO NOTHING`; V11 uses `NOT EXISTS` plus `ON CONFLICT`; V9 uses `CREATE TABLE IF NOT EXISTS`; V10 uses `ADD COLUMN IF NOT EXISTS` / `CREATE TABLE IF NOT EXISTS`; V12 uses `DROP ... IF EXISTS`. V8 is migration-safe for one run; it inserts migrated PARTNER roles, deletes PARTNER rows, drops/re-adds the check constraint, and updates BUYER description.
- Ordinary application restart: Flyway validates checksums, no seed rerun; `AdminBootstrapRunner` returns immediately without the flag; no users created. Outbox relay starts if enabled.
- Repeated `--bootstrap-admin` attempts: PostgreSQL advisory lock (`524_356_001`) serializes; `existsByRoleCode(ADMIN)` refuses with `BootstrapException` if any ADMIN role assignment exists; duplicate email also refused. Process exits with code 1. `ensureSuperAdminGroup` is only reached after these checks, so normal repeat does not recreate the group.
- `ensureSuperAdminGroup` itself deletes and reinserts all group-permission rows for `SUPER_ADMIN` each call; it converges to "all current permissions", but is not row-identity idempotent (new mapping rows each time) and relies on being called inside the bootstrap transaction.
- `AdminBootstrapService` password validation is only length 8–128; it does not apply `validatePasswordPolicy` complexity or HIBP checks used by registration/reset.

### 5.4 Four categories clearly separated

1. **Flyway migration data:** roles (final ADMIN/BUYER), 42 permissions, role-permission mappings (ADMIN all 42; BUYER none), legacy PARTNER migration/removal, check constraints, indexes, audit trigger, DDL. Created once when Flyway migrates the schema.
2. **Application startup seed data:** none on ordinary startup. `AdminBootstrapRunner` is an operator-invoked command (`--bootstrap-admin`), not ordinary startup; it creates the first admin, ADMIN role assignment, `SUPER_ADMIN` group membership, and `ADMIN_BOOTSTRAPPED` audit row.
3. **Manually inserted data:** no SQL manual-insert script or documented manual `INSERT` for M01 was found. Operators are documented to use the bootstrap command with environment variables. Any direct manual DB inserts are outside repository evidence and not verifiable here.
4. **Runtime-created business data:** users from registration/staff creation, OTP challenges, refresh sessions, password history, role/user permission changes, permission groups if using bootstrap, audit logs, outbox events, processed events, replay audit rows, lockout counters, token versions.

---

## 6. Database and Entity Relationships

### 6.1 Table inventory (current final schema)

| Table | Purpose | Primary Key | Columns / key constraints | Indexes / notes | Used by |
|---|---|---|---|---|---|
| `user_accounts` | User identity and credentials | `id UUID` | `email` unique nullable, `phone` unique nullable, `password_hash` not null, `full_name` not null (150), `account_status` not null check `PENDING_VERIFICATION|ACTIVE|SUSPENDED|DEACTIVATED`, `is_internal_staff` boolean default false, `token_version` int default 0, `created_at`, `updated_at`, `failed_login_count` int default 0, `locked_until`, `password_changed_at` (V10; MFA columns dropped in V12) | `idx_user_accounts_status(account_status)`; check at least one of email/phone | Registration, login, OTP verify, profile, admin user/status/staff/customers, refresh, outbox/stats, StaffOffboarded |
| `roles` | Public role catalog | `id UUID` | `code VARCHAR(32)` unique check `ADMIN|BUYER`, `description` | Fixed seed IDs | Role lookup, role-permission admin, bootstrap, guard |
| `user_roles` | User-to-role assignments | `(user_id, role_id)` | FKs `user_id → user_accounts(id) ON DELETE CASCADE`, `role_id → roles(id) ON DELETE CASCADE`; `assigned_by`, `assigned_at` | No extra index beyond PK | Registration, admin permissions, token issuance, guard, stats/customers, V8 migration |
| `permissions` | Permission catalog | `id UUID` | `code VARCHAR(100)` unique, `module_scope VARCHAR(32)` not null, `description` | — | Seed, role/user grants, token effective permissions |
| `role_permissions` | Role→permission mapping | `(role_id, permission_id)` | FKs both `ON DELETE CASCADE` | — | V5/V7/V11 seeds, role permission admin, effective permissions, guard |
| `user_permissions` | Direct user permission grants (optional `location_scope`) | `id UUID` | FKs `user_id → user_accounts ON DELETE CASCADE`, `permission_id → permissions ON DELETE CASCADE`; `location_scope UUID`, `assigned_by`, `assigned_at` | unique partial `uq_user_perm_global(user_id, permission_id) WHERE location_scope IS NULL`; `uq_user_perm_scoped(user_id, permission_id, location_scope) WHERE location_scope IS NOT NULL`; `idx_user_permissions_user_id` | Staff creation, user permission admin, profile, effective permissions, guard |
| `permission_groups` | Permission group definitions | `id UUID` | `code VARCHAR(64)` unique, `name VARCHAR(128)` not null, `description`, `created_at`, `updated_at` | — | V9 DDL; bootstrap `SUPER_ADMIN`; service API (no controller) |
| `group_permissions` | Group→permission mapping | `(group_id, permission_id)` | FKs both `ON DELETE CASCADE` | `idx_group_permissions_group` | Bootstrap group, effective permissions |
| `user_permission_groups` | User→group membership | `(user_id, group_id)` | FKs both `ON DELETE CASCADE`; `assigned_by`, `assigned_at` | `idx_user_permission_groups_user` | Bootstrap membership, effective permissions, unused group methods |
| `refresh_sessions` | Refresh token rotation families | `id UUID` | FK `user_id → user_accounts ON DELETE CASCADE`; `token_hash` unique not null, `family_id` not null, `revoked` boolean default false, `device_info`, `expires_at`, `created_at`, `revoked_at` | `idx_refresh_sessions_user_id`, `idx_refresh_sessions_family_id` | Token issuance/refresh/logout/status changes/offboarding |
| `otp_challenges` | OTP challenges | `id UUID` | FK `user_id → user_accounts ON DELETE CASCADE` nullable; `target` not null, `channel` check `EMAIL|SMS`, `purpose` check `REGISTRATION|LOGIN|PASSWORD_RESET`, `otp_hash`, `attempts` default 0, `verified` default false, `expires_at`, `created_at` | `idx_otp_challenges_target_purpose(target, purpose, created_at DESC)` | Registration, OTP request/verify, password reset |
| `password_history` | Previous password hashes | `id UUID` | FK `user_id → user_accounts ON DELETE CASCADE`; `password_hash`, `created_at` | `idx_password_history_user(user_id, created_at DESC)` | Registration, password reset reuse check/history |
| `identity_audit_logs` | Append-only security audit | `id UUID` | `actor_id`, `target_user_id`, `action VARCHAR(64)` not null, `metadata JSONB`, `correlation_id`, `created_at`; no FKs | `idx_identity_audit_target(target_user_id, created_at DESC)`; trigger `trg_identity_audit_logs_append_only` rejects UPDATE/DELETE | All auth/admin events, offboarding |
| `outbox_events` | Transactional outbox for Kafka | `id UUID` | `aggregate_id`, `event_type`, `topic`, `payload TEXT`, `status` check `PENDING|PUBLISHED|FAILED`, `retry_count` default 0, `created_at`, `published_at`, plus V6 `next_retry_at`, `last_error`, `failed_at` | `idx_outbox_events_status_created(status, created_at)`, `idx_outbox_events_pending_retry(status, next_retry_at, created_at)`, `idx_outbox_events_failed_lookup(status, failed_at, created_at)` | Registration, OTP, admin changes, offboarding, relay, outbox admin |
| `outbox_replay_audit` | Admin outbox replay audit | `id UUID` | FK `outbox_event_id → outbox_events(id)` (no cascade); `actor_id`, `replayed_at`, `previous_status`, `new_status`, `outcome`, `reason`, `correlation_id` | `idx_outbox_replay_audit_event(outbox_event_id, replayed_at)`, `idx_outbox_replay_audit_actor(actor_id, replayed_at)` | Outbox replay |
| `processed_events` | Consumer idempotency | `(event_id, consumer_group)` | `processed_at` | — | StaffOffboardedConsumer |

Tables created in V10 and removed in V12: `recovery_codes`, `user_mfa_secrets`; columns `user_accounts.mfa_enabled` and `mfa_secret` were also dropped. `failed_login_count`, `locked_until`, `password_changed_at` remain and are used by `UserAccount`/`AuthServiceImpl`/`AccountSecurityServiceImpl`.

### 6.2 ER diagram

```mermaid
erDiagram
    USER_ACCOUNTS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : assigned_to
    ROLES ||--o{ ROLE_PERMISSIONS : maps
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : included
    USER_ACCOUNTS ||--o{ USER_PERMISSIONS : granted
    PERMISSIONS ||--o{ USER_PERMISSIONS : permission
    USER_ACCOUNTS ||--o{ USER_PERMISSION_GROUPS : member
    PERMISSION_GROUPS ||--o{ USER_PERMISSION_GROUPS : contains
    PERMISSION_GROUPS ||--o{ GROUP_PERMISSIONS : maps
    PERMISSIONS ||--o{ GROUP_PERMISSIONS : included
    USER_ACCOUNTS ||--o{ REFRESH_SESSIONS : owns
    USER_ACCOUNTS ||--o{ OTP_CHALLENGES : requests
    USER_ACCOUNTS ||--o{ PASSWORD_HISTORY : history
    OUTBOX_EVENTS ||--o{ OUTBOX_REPLAY_AUDIT : replayed
    USER_ACCOUNTS ||--o{ IDENTITY_AUDIT_LOGS : target_actor
    OUTBOX_EVENTS ||--o{ PROCESSED_EVENTS : none
```

Audit logs have logical `actor_id`/`target_user_id` references without DB FKs. `processed_events` is independent. `user_roles.assigned_by`, `user_permissions.assigned_by`, `user_permission_groups.assigned_by`, and `outbox_replay_audit.actor_id` are logical user UUIDs without FKs.

### 6.3 Connection of user, role, permission data

- User → roles: `user_roles` join table with assigned timestamp/actor.
- Role → permissions: `role_permissions` join table.
- User → direct permissions: `user_permissions`, optionally scoped to a location UUID; unique partial indexes prevent duplicate global/scoped grants.
- User → permission groups: `user_permission_groups`; group → permissions: `group_permissions`.
- Effective permissions computed in `PermissionGroupServiceImpl.effectivePermissions` = distinct union of role permissions, group permissions, and direct permissions. Only `AuthServiceImpl.issueTokenBundle` and profile direct-only mapping use these relations.

### 6.4 Database complexity findings

- **Six tables implement one authorization concern** (`roles/user_roles/role_permissions` plus `permission_groups/group_permissions/user_permission_groups` plus `user_permissions`). For only two public roles, the group stack has no API and only bootstrap uses it; `SUPER_ADMIN` is effectively a second way to grant "all permissions" alongside V11's ADMIN role grant.
- **Duplicate sources of "all permissions for admin":** V11 grants all 42 to the ADMIN role, while bootstrap also creates a `SUPER_ADMIN` group containing all permissions and assigns it to the first admin. Either mechanism alone would give the same authority to that user; the group adds tables, caching, and lockout-guard blind spots.
- **Permission catalog contains retired M02 rows** (`PARTNER_APPROVE`, `PROCUREMENT_CREATE`, `WAREHOUSE_RECEIVE`) that no service checks after M02 removal; ADMIN nevertheless carries them in its token.
- **Redundant/unused data paths:** `password_history` duplicates the current hash on each reset and does not record the new hash; no cleanup for expired `refresh_sessions` or `otp_challenges` was found. `permission_groups.updated_at`/`created_at` are maintained only by JPA entity hooks; no API updates them besides unused service methods.
- **`AdminCustomerService` bypasses entities** with raw SQL joins; without `user_roles`/`roles` joins, customer listing cannot use `UserAccountRepository` methods. This is reasonable for reporting but another SQL path to maintain.
- **Audit logs intentionally have no FKs** to preserve history; that is appropriate, not a defect.

---

## 7. JWT and Security Configuration

### 7.1 JWT structure and claims

Access token JWT (RS256):

- Header: `alg=RS256`, `typ=JWT`, `kid` from `revocart.identity.jwt.key-id` (default `revocart-identity-key-1`).
- Payload claims created by `JwtTokenProvider.issueAccessToken`:
  - `iss`: `revocart.identity.jwt.issuer` (default `https://auth.local.revocart.internal`).
  - `sub`: user UUID string.
  - `jti`: random UUID string per token.
  - `iat`: issue time epoch seconds.
  - `exp`: expiration epoch seconds (`access-token-ttl`, default 15m).
  - `roles`: array of role code strings (`ADMIN`, `BUYER`).
  - `permissions`: array of effective permission code strings (sorted distinct).
  - `isInternalStaff`: boolean.
  - `tokenVersion`: integer from `user_accounts.token_version`.
- No PII (email/phone/name) is placed in the token. The gateway's `IdentityContextGlobalFilter` can propagate `staffId` if a `staffId` claim exists; M01 does not set that claim in `JwtTokenProvider`.

### 7.2 Token signing, validation, expiry

- **Signing:** `JwtTokenProvider` uses Nimbus `RSASSASigner` with an RSA key pair from PEM env properties; if PEM is absent, it generates an ephemeral 2048-bit RSA key unless profile is production/staging or `require-configured-keys=true`, in which case startup fails. Ephemeral keys mean access tokens become invalid after restart.
- **JWKS:** public key published at `/api/v1/auth/.well-known/jwks.json`; only public JWK fields.
- **M01 validation:** `SecurityConfig.jwtDecoder` builds `NimbusJwtDecoder.withPublicKey(tokenProvider.getPublicKey())` and sets a `DelegatingOAuth2TokenValidator` with default timestamp validation + issuer validation + `AccountStateTokenValidator`. `AccountStateTokenValidator` reads `user_accounts` on every authenticated request and rejects a token if user is missing, status is not `ACTIVE`, or `tokenVersion` claim differs from DB value.
- **Gateway/peer validation:** Gateway uses `NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri)`; each service uses `NimbusJwtDecoder.withJwkSetUri(jwkSetUri)`. These decoders validate signature and timestamp; their configured code does not add `AccountStateTokenValidator` or issuer validation explicitly (Spring default validation for decoder may include timestamp only). Gateway additionally runs `TokenRevocationGlobalFilter` against Redis.
- **Expiry:** access token default 15 minutes; refresh token default 7 days. Access token expiry is enforced by Spring JWT validation; refresh expiry checked in `AuthServiceImpl.refresh`. No scheduled prune of expired sessions/OTPs.

### 7.3 Refresh-token storage and lifecycle

- Stored in `refresh_sessions` as SHA-256 hex hash; raw token returned once to caller. Fields: id, userId, tokenHash (unique), familyId, revoked, deviceInfo, expiresAt, createdAt, revokedAt.
- On login/verify: new family UUID, new session row.
- On refresh: old row revoked + new row same family; reuse of a revoked token revokes entire family and audits `REFRESH_TOKEN_REUSE_DETECTED`.
- On logout: optional single refresh token revoke or revoke all sessions; access jti revoked in Redis.
- On permission/status change: sessions revoked for target/all role users and tokenVersion incremented.
- `TokenRevocationService` writes `revocart:revoked:jti:<jti>` with remaining TTL and `revocart:usertv:<userId>` with 24h TTL; Redis failures are logged and ignored (DB tokenVersion checks in M01 still apply).

### 7.4 Security filter chain and provider

- `SecurityConfig`: `@EnableWebSecurity`, `@EnableMethodSecurity`, stateless sessions, CSRF disabled, CORS configured for `http://localhost:*` with credentials and all headers, exposing `X-Correlation-Id`; `OPTIONS /**` permitAll; health/info/swagger/docs permitAll; public auth paths permitAll; `/api/v1/auth/logout` authenticated; `/api/v1/admin/**` requires any of 7 identity permissions; `/internal/**` permitAll (controller checks header); any other request authenticated.
- OAuth2 resource server JWT with `IdentityJwtAuthenticationConverter`; custom authentication entry point/access-denied handler produce `ErrorResponse` JSON. Both `oauth2ResourceServer` and `exceptionHandling` register the same handlers (duplicate configuration).
- Authentication provider is Spring Security's JWT resource-server authentication manager; no custom username/password `AuthenticationProvider` or `UserDetailsService`. Login validates credentials manually in `AuthServiceImpl`.
- Password encoder: `BCryptPasswordEncoder` bean.
- Public endpoints: register, OTP request/verify, login, token refresh, password-reset request/confirm, JWKS, actuator health/info, swagger/docs, OPTIONS. Protected: `/api/v1/auth/logout`, `/api/v1/users/**`, admin endpoints; internal stats uses static internal token instead of JWT.
- Role/permission extraction: `IdentityJwtAuthenticationConverter` maps every `roles` entry to `ROLE_<UPPERCASE>` and every `permissions` entry directly as authority. Gateway's `RevocartJwtAuthenticationConverter` filters roles to `ADMIN`/`BUYER` before mapping; M01 converter does not filter.
- Rate limiting: `RateLimitConfig` registers `AuthRateLimitFilter` on `/api/v1/auth/login`, `/api/v1/auth/otp/request`, `/api/v1/auth/otp/verify`; default 10 requests per 1m per client key (first `X-Forwarded-For` value or remote address, path-scoped). `AuthRateLimiter` uses Redis fixed-window when available, else local `ConcurrentHashMap`; gateway also rate-limits login (10/m) and OTP (5/m), so both layers apply on gateway traffic.
- CORS/CSRF: CORS localhost patterns; CSRF disabled because stateless bearer API. This is consistent with JWT-only auth but means any future cookie auth must revisit CSRF.

### 7.5 Other microservices consuming identity

- All business services and gateway read the JWKS URI from config (default identity port 8081). They convert JWT roles/permissions to authorities and enforce service-specific rules. They do not persist identity tokens.
- Gateway strips client-supplied identity headers (`X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id` and configured stripped headers) and sets verified context headers downstream; services can also trust JWT directly.
- Reporting service is the only service directly calling M01 (internal stats) using shared `X-Internal-Token`. Notifications receives HTTP calls from M01 for OTP/password-reset delivery.
- Public role enum `PublicRole` is defined in M01 only; peer services rely on string claims/converter sets, creating duplicated role/allowed-role logic.

### 7.6 Security configuration findings

- Duplicate 401/403 handlers inside `SecurityConfig` (`oauth2ResourceServer` and `exceptionHandling`) write the same error.
- Security config, CORS, error writer, JWT converter, and JWKS URI defaults are copy-pasted across gateway and 9 services; a change to token claims/validation requires edits in many modules.
- Gateway's `TokenRevocationGlobalFilter` checks Redis but downstream services called directly (bypassing gateway) do not check revocation/status; M01 itself does DB tokenVersion check, but peer services only check signature/expiry.
- `/internal/**` is `permitAll` at filter-chain level in M01 and peer services; M01 controller checks the shared token, but this relies on every internal endpoint implementing the check. The default internal token value exists as a fallback (`revocart-local-internal-token`), which is documented as local-dev only.
- `AccountStateTokenValidator` performs a DB query per authenticated M01 request; no caching, which is simple/safe but adds DB load.
- `AuthRateLimitFilter` trusts the first `X-Forwarded-For` value for client key; when M01 is reachable directly, a client can spoof that header to change rate-limit buckets.
- Password reset endpoints have no identity rate-limit path and no gateway sensitive-policy match (`auth-login` and `auth-otp` only), and password-reset confirm does not count failed OTP attempts.

---

## 8. Complexity Analysis

| Area | Current Implementation | Complexity | Why It Is Complex | Simplification Opportunity |
|---|---|---|---|---|
| Authentication | `AuthServiceImpl` is a large class (registration, OTP, login, refresh, logout, token issuance, password policy, audit, outbox, notification). Password policy duplicated in `AccountSecurityServiceImpl.validatePasswordPolicy`. Reset does not revoke tokens/sessions or count OTP failures. Login lockout writes roll back with `IdentityException`. `verifyOtp` issues tokens for any OTP purpose including `PASSWORD_RESET`. | High | Multiple independent flows share one service; hidden rollback semantics; duplicated policy; security gaps. | Extract a single `PasswordPolicy` component; fix reset to bump tokenVersion/revoke sessions and record new hash; count reset attempts; restrict `verifyOtp` token issuance to REGISTRATION/LOGIN; make failed-login writes persist using a separate transaction/audit recorder. |
| Authorization | URL rule any-of-7 identity permissions + method exact `@PreAuthorize`; `AdminCustomerController` repeats the same 7-code expression; gateway role check + service URL check + method check. `AdminLockoutGuard` native SQL checks only role/direct, not groups. | Medium | Same decision enforced at 2–3 layers with duplicated strings; URL gate is broad while methods are narrow; group permissions are invisible to guard. | Keep method-level permission checks as the single M01 authority; use a shared permission constant/list; remove redundant `AdminCustomerController` expression if URL matcher retained; include groups in lockout query or stop using groups. |
| Roles | Only `ADMIN` and `BUYER` public roles; `PARTNER` migration code remains in V3/V8; `SUPER_ADMIN` is a group, not a role; `isSuperAdmin` unused. | Low–Medium | Role semantics split between public roles and group "Super Admin"; peer services duplicate allowed role set. | Keep `ADMIN`/`BUYER`; document `SUPER_ADMIN` as a group privilege or retire it; move allowed-role constants to shared code if a common security module is introduced. |
| Permissions | 42 seeded codes including 3 retired M02 codes; ADMIN gets all via V11; other services mostly check `hasAnyAuthority` groups of 3–7 codes, so many codes are operationally equivalent; BUYER has no default permissions. | High | Catalog granularity is much finer than enforcement; every M03–M10 module check is an OR over every permission in that module; unused M02 rows still sit in ADMIN's token. | Remove retired M02 codes with a new migration; decide whether to keep fine-grained codes (then enforce per action) or collapse each module's OR group into fewer codes. Do not change API contracts or `@PreAuthorize` strings without coordinated service changes. |
| Seed Data | Seed spread across V3 (roles + 38 permissions + legacy PARTNER), V5 (2 permissions + 5 ADMIN grants), V7 (table + 2 permissions + 2 ADMIN grants), V11 (ADMIN all 42). `SUPER_ADMIN` group created only at bootstrap. | Medium | Final role-permission state requires reading three later migrations; retired role/permission data is created and then partly removed; effective admin authority comes from both V11 role grant and bootstrap group. | Add a new migration (not edit old ones) to clean retired M02 permissions and document final expected seed; choose one mechanism for Super Admin (role permissions or group) and test idempotency. |
| DTOs and Mapping | `IdentityMapper` maps only profiles; `UserProfileResponse.permissions` shows direct grants only while token uses effective permissions; request DTOs directly use entity/security enums (`PublicRole`, `OtpChannel`, `OtpPurpose`, `AccountStatus`); `UpdateUserPermissionsRequest` reuses `CreateStaffUserRequest.PermissionGrantItem`; 15 request records for 22 endpoints; error classes duplicated (`ErrorResponse`, gateway `ErrorResponse`, common `ApiError`). | Medium | UI cannot see effective permissions from profile; contract is coupled to DB/enums; nested DTO reuse obscures ownership; error contracts drift. | Keep response fields unchanged where possible; add or clarify an effective-permission list only if API can change safely; introduce stable API enum DTOs if cross-service contracts allow; move shared error/response records to common. |
| Security Configuration | `SecurityConfig` duplicates 401/403 handler configuration; 10 modules copy CORS/JWT-decoder/converter/error-writer setup; two rate-limit layers (gateway + M01); `AuthRateLimitFilter` trusts `X-Forwarded-For`; `/internal/**` permitAll with manual token; `AccountStateTokenValidator` DB read per request; gateway revocation Redis check not mirrored in peers. | High | Security behavior changes require editing many files; overlapping layers can produce different outcomes by entry path; internal endpoints rely on per-controller checks. | Create a shared security starter/configuration for common resource-server, CORS, 401/403, and JWKS setup; remove duplicate handlers in M01; fix trusted-proxy handling for rate limiting; keep JWT validation unchanged but document/cover direct-service access. |
| Database | 16 tables; two parallel authorization models (roles + direct permissions + permission groups); V10 added then V12 removed MFA tables/columns; `password_history` bug; `refresh_sessions`/`otp_challenges` unbounded; raw SQL `AdminCustomerService` and `AdminLockoutGuard` bypass entities; `perm:effective` cache not invalidated by role/user changes; guard ignores groups. | High | Many join tables and paths for few roles; stale cache can feed new tokens old permissions; guard SQL and entity writes duplicate rules; cleanup missing. | Keep tables needed for API, but stop using unused group API/tables (requires migration decision); invalidate effective-permission cache on all grants/role changes; either include groups in guard or make roles the single permission source; add scheduled cleanup for expired refresh/OTP rows; fix password history writes. |
| Dependencies | M01 needs PostgreSQL, Redis, Kafka, notification HTTP, HIBP HTTP, `revocart-common`, Nimbus JOSE. HIBP and notification calls happen inside registration/reset/login-adjacent transactions; `PermissionGroupServiceImpl` requires Redis bean for effective permissions (unlike `TokenRevocationService` which tolerates absence). | Medium | Synchronous external HTTP inside transactions increases latency/failure coupling; Redis becomes a hard dependency for token issuance (not for basic DB login validation); Kafka outbox adds scheduler/retry complexity. | Keep outbox (needed for reliability); move HIBP/notification calls outside long transactions or use bounded async where safe; make effective-permission cache tolerant of Redis absence (or clearly require Redis); document Kafka/Redis operational prerequisites. |
| Interfaces and Abstractions | Six service interfaces with single implementations (`AuthService`, `UserProfileService`, `AccountSecurityService`, `AdminIdentityService`, `RolePermissionService`, `PermissionGroupService`); `PermissionGroupService` exposes 11 methods, most unused; `IdentityAuditRecorder` and private `recordAudit` methods duplicate audit writes; two password-policy methods; multiple `recordAudit` implementations. | Medium | Extra indirection does not add multiple implementations; unused group API suggests intended feature not wired to controllers; audit logic duplicated. | Remove unused `PermissionGroupService` methods or wire them; collapse interface+impl only if team convention allows (not functionally risky); centralize audit writing and password policy. |

### 8.1 Specific evidence-backed findings

1. **Retired M02 permissions still seeded and granted to ADMIN:** `PARTNER_APPROVE`, `PROCUREMENT_CREATE`, `WAREHOUSE_RECEIVE` in V3; V11 grants all `permissions` to ADMIN. No non-test reference outside M01.
2. **Login lockout persistence defect:** `AuthServiceImpl.login` is `@Transactional` and throws `IdentityException` on wrong password; the failed-count update and `LOGIN_FAILED` audit are in the same transaction and roll back.
3. **OTP purpose not restricted to token issuance:** `AuthServiceImpl.verifyOtp` issues tokens for any verified OTP purpose; `PASSWORD_RESET` OTPs can be used at `/auth/otp/verify` to obtain tokens without changing the password.
4. **Password reset does not invalidate existing access/refresh tokens:** `AccountSecurityServiceImpl.confirmPasswordReset` updates the hash but never increments `token_version` or revokes `refresh_sessions`; it also does not increment `attempts` on wrong OTP, and `/auth/password-reset/confirm` has no rate-limit matcher.
5. **Password history inconsistency:** reset saves `user.getPasswordHash()` (old hash, already in history) before setting the new hash; the new hash is not appended. `findTop5...` reuse check therefore misses the most recent password after reset.
6. **Effective-permission cache staleness:** `PermissionGroupServiceImpl.effectivePermissions` caches for 300s in Redis; `RolePermissionServiceImpl.replacePermissions` and `AdminIdentityServiceImpl.updateUserPermissions` do not delete `perm:effective:<userId>`. New tokens issued within the TTL can carry old permissions.
7. **Lockout guard ignores permission groups:** `AdminLockoutGuard.activeAdministratorCanManagePermissions` SQL checks `user_permissions` and `user_roles`+`role_permissions`, not `user_permission_groups`/`group_permissions`. Bootstrap-created `SUPER_ADMIN` grants are not counted; conversely groups cannot satisfy the guard.
8. **Permission group API has no controller:** `PermissionGroupService` create/get/list/update/delete/assign methods have no production callers; only `ensureSuperAdminGroup`, `listGroups`, `assignGroupToUser`, `effectivePermissions` are used. `isSuperAdmin` has no production caller.
9. **`/internal/**` is permitAll in M01 and peers:** only `InternalIdentityController` manually compares `X-Internal-Token`; fallback default value is hard-coded in multiple config/code locations.
10. **Duplicate 401/403 handlers:** `SecurityConfig.securityFilterChain` registers identical `authenticationEntryPoint`/`accessDeniedHandler` under both `.oauth2ResourceServer(...)` and `.exceptionHandling(...)`.
11. **Duplicate role/authority mapping logic:** gateway filters allowed roles to `ADMIN`/`BUYER`; M01 `IdentityJwtAuthenticationConverter` accepts any role string; peer `RevocartJwtAuthenticationConverter` duplicates conversion in every module.
12. **`AdminCustomerController` repeats the exact seven-permission `hasAnyAuthority` already enforced by `SecurityConfig` URL matcher.**
13. **Broad class-level `hasAnyAuthority` groups in peer services:** e.g. `services/revocart-catalog-search-service` admin controllers use `hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')`; `services/revocart-payment-service` uses `PAYMENT_READ/REFUND/RECONCILE/PAYOUT_EXECUTE` as one group; many controllers expose no per-permission separation despite 42 permission rows.
14. **Synchronous external calls inside M01 transactions:** `PasswordBreachService.isBreached` in `AuthServiceImpl` register and `AccountSecurityServiceImpl` reset; `NotificationInternalClient` calls in `requestOtp`/`requestPasswordReset`; timeouts 5s/8s can hold DB transactions.
15. **OTP/password reset code delivery is best effort:** `NotificationInternalClient` catches all `RuntimeException` and logs, so user receives success even if delivery fails.
16. **Manual `PermissionGroupServiceImpl` cache methods require `StringRedisTemplate`**; unlike `TokenRevocationService` it injects `StringRedisTemplate` directly (no `ObjectProvider`), so a missing Redis bean would fail context creation and Redis errors are not degraded gracefully in `effectivePermissions`.

---

## 9. Simplification Proposal (proposal only — no implementation in this phase)

### 9.1 What should remain unchanged

- Public roles `ADMIN` and `BUYER` and all existing REST paths/request/response DTO fields.
- RS256 JWT + JWKS contract, claim names (`roles`, `permissions`, `tokenVersion`, `isInternalStaff`), token TTL defaults, and gateway/peer JWKS integration.
- Refresh-token rotation with hashed storage, reuse detection, and `token_version`-based revocation.
- Append-only `identity_audit_logs` trigger and transactional outbox/Kafka events consumed by other services.
- Shared internal token check for `/internal/v1/identity/stats` and the reporting integration.
- Existing Flyway migrations (never edit old versions; use new migrations for any seed cleanup).
- API contracts to avoid breaking frontend/other services.

### 9.2 Safe simplifications (low risk)

1. **Remove duplicate 401/403 handler registration** in `SecurityConfig` (keep one pair).
2. **Extract one `PasswordPolicy` component** and use it from registration, reset, and (as policy allows) staff/bootstrap; keep messages/error codes identical.
3. **Centralize audit writing** in `IdentityAuditRecorder` (including transactional audit for normal success and `REQUIRES_NEW` for rejected operations); remove duplicated private `recordAudit` methods.
4. **Use a shared constant for the seven identity permissions** in `SecurityConfig` and controller annotations (or remove the redundant `AdminCustomerController` expression while keeping the URL matcher and method rules — verify with existing tests).
5. **Invalidate `perm:effective:<userId>`** in role-permission replacement, user-permission replacement, and any grant changes; this is a strict bug fix with no contract change.
6. **Add rate-limit coverage** for `/api/v1/auth/password-reset/request` and `/confirm` (configuration only; no security weakening).
7. **Fix transactional persistence of failed-login counters/logout?** (login failure counter/lock) by moving audit/counter writes to correct transaction boundaries or `REQUIRES_NEW`, preserving error responses.
8. **Correct password reset history writes** and add token-version bump/session revocation; keep `204` and error codes.
9. **Restrict OTP token issuance** to intended purposes (reject `PASSWORD_RESET` at `/otp/verify` or route reset OTP through reset confirm only).
10. **Document/remove unused permission group methods and `isSuperAdmin` callers** only after confirming no branch/service uses them; do not drop tables yet.

### 9.3 Moderate changes (require regression + integration testing)

1. **Single authorization layer in M01:** choose method-level `@PreAuthorize` as the source of truth; simplify URL matcher to authenticated `/api/v1/admin/**` plus gateway `ROLE_ADMIN`, or keep a minimal URL gate. Update tests for 401/403 response parity.
2. **Include permission groups in `AdminLockoutGuard` or retire the group path for admin authority:** if groups remain, update native SQL to include group permissions; if not, remove `SUPER_ADMIN` creation from bootstrap and rely on V11 ADMIN role permissions (requires verifying existing environments).
3. **Consolidate permission enforcement groups across services:** before changing any codes, inventory each service's `hasAnyAuthority` expressions and tests; introduce shared permission constants; do not remove individual codes until each service uses them distinctly.
4. **Seed cleanup migration:** new Flyway version to delete unused M02 permissions (and their `role_permissions`), normalize ADMIN grants; keep old V3/V5/V7/V11 immutable. Test `FlywayUpgradeIT` and `RolePermissionSeedTest`.
5. **Cache/Redis robustness:** make `PermissionGroupServiceImpl` tolerate missing Redis (fallback to DB) or document Redis as mandatory; add scheduled cleanup for expired refresh sessions and OTP challenges (new migration optional index).
6. **Shared security starter:** move repeated resource-server/CORS/error-writer/JWT-converter pieces into `revocart-common` or a new security module. Moderate because it touches all services and their tests; behavior must remain identical.

### 9.4 High-risk changes (affect auth, authorization, DB or dependent services)

1. **Redesigning RBAC** (for example collapsing 42 permissions into per-module roles or moving all checks to role-only) changes JWT `permissions` claims, peer `@PreAuthorize` strings, and API behavior; requires coordinated changes across all 9 services and gateway.
2. **Changing JWT validation** (for example adding `AccountStateTokenValidator`/Redis revocation checks to every peer service, or changing claim names/signing keys) affects all services and deployment key configuration.
3. **Removing `permission_groups`, `group_permissions`, `user_permission_groups` or changing `user_permissions` shape** requires a DB migration, data backfill, and contract review; high risk for existing environments.
4. **Changing password reset/login security behavior** (token invalidation policy, lockout thresholds, OTP purpose rules, history depth) affects active sessions and users; requires regression tests and rollout communication.
5. **Changing bootstrap strategy** (removing `SUPER_ADMIN` group, changing env vars or requiring a seed admin) affects initial environment setup and operator docs.
6. **Moving from Flyway seed data to Java initializer or vice versa**, or editing applied migrations, risks Flyway checksum failures and non-idempotent seed behavior across environments.

### 9.5 Answers to the design questions

- **Is the current role/permission design appropriate?** Partly. Two public roles are appropriate and simple. The 42-code catalog is over-granular for current enforcement (most services check all codes for a module as one OR group), and the three parallel grant mechanisms (role permissions, direct user permissions, permission groups) create unnecessary complexity. Keep public roles; keep permissions only where per-action checks actually differ; remove retired M02 codes; keep a single admin authorization path.
- **Should the seed-data strategy change?** Keep Flyway as the single schema/seed mechanism, but add a new migration to clean obsolete M02 permissions and document the final expected state. Stop having bootstrap create a second `SUPER_ADMIN` all-permissions mechanism unless the group feature is wired and documented. Keep bootstrap command only for first-admin creation and enforce the same password policy.
- **Can API contracts remain unchanged?** Yes for safe/moderate simplifications if response/request DTO fields, error codes, status codes, and endpoint paths stay fixed. Fixes to password reset/token invalidation change security behavior but not JSON fields. Do not add/remove fields until frontend and service consumers are reviewed. Note current contract quirks to keep or deliberately version later: `UserProfileResponse.permissions` exposes direct grants only; `AuthTokenResponse.user.roles` is sorted; `Page` responses use framework wrapper; `ErrorResponse` shape is identity-specific.

---

## 10. Dependencies and Inter-Service Impact Analysis

| Consumer | Coupling to M01 | Impact if M01 changes |
|---|---|---|
| Gateway | Route paths for auth/users/admin identity; JWKS URI; Redis keys (`revocart:revoked:jti:*`, `revocart:usertv:*`); role mapping (`ADMIN`/`BUYER`); admin path role rule. | Any path rename, role rename, JWKS URI/key format change, or Redis key/TTL change breaks gateway auth. Gateway denies `/api/v1/internal/**` only; M01 `/internal/**` is not routed there. |
| All business services | JWKS URI + JWT `roles`/`permissions` claims; `RevocartJwtAuthenticationConverter` expectations; role names `ADMIN`/`BUYER`; permission codes in `@PreAuthorize`/URL rules. | Changing token claim names, permission codes, role codes, issuer/JWKS path, or validation keys breaks authorization in every service. Keep old JWKS available during key rotation. |
| Reporting service | Calls M01 internal stats with `X-Internal-Token`; expects map keys `totalUsers`, `buyers`, `admins`, `activeAccounts` (tests use `totalUsers`/`buyers` at least). | Changing stats path, token header, or map keys breaks reporting customer section (reporting degrades sections on failure). |
| Support/notification service | Receives M01 calls to `/internal/v1/notifications` (OTP/password reset); no identity data read directly. | Changing notification path/payload or removing calls affects OTP delivery; failures are best-effort and do not fail M01 requests currently. |
| M08 Operations/Workforce + Kafka consumers | M01 publishes `UserAccountRegistered`, `OtpRequested`, `UserAccountStatusChanged`, `UserPermissionsChanged` to `revocart.identity.account-status.v1`; consumes `revocart.workforce.staff.v1` `StaffOffboarded`. | Changing event topic names, event types, envelope/payload keys (`userId`, `role`, `accountStatus`, `previousStatus`, `newStatus`, `tokenVersion`), or outbox schema affects consumers and offboarding flow. |
| Local infrastructure | PostgreSQL `revocart_identity`; Redis; Kafka. | Any schema migration or Redis key change affects running environments; adding mandatory Redis dependency changes startup requirements. |

No files outside M01 were modified during this audit. No database records or migrations were changed. No credentials or secrets are included; all example codes/tokens are redacted placeholders.
