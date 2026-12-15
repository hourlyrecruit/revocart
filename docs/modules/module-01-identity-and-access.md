# Module 01 — Identity & Access Management

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 1 — Platform Foundation  
**Reconciled Proposed Service(s):** #1 Identity and Access Service (`revocart-identity-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Implemented in `services/revocart-identity-service` (Phase 1). Permission-code authorization, role-permission mapping, and the first-admin bootstrap command are described in sections 8–10.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 01 is the authoritative owner of user identity, authentication integration, public application roles (`ADMIN`, `BUYER`, `PARTNER`), internal staff identity linkage, fine-grained permissions, session/refresh-token lifecycle, and account activation/revocation.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream** | `revocart-gateway` | Public auth traffic routing & edge rate-limiting |
| **Upstream / Internal** | All Business Modules (M02–M10) | Token/JWKS verification and permission resolution |
| **Downstream (Async)** | **M09** Notification (via Kafka / internal command) | Dispatch OTP, password reset, and account status notifications (SMS/Email) |
| **Downstream (Linked)** | **M08** Workforce Management | References `userId` to associate internal staff profiles, job functions, and store locations |
| **Downstream (Linked)** | **M02** Partner Management | References `userId` to associate partner owner/operator accounts |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **KYC & Partner Business State:** KYC status, business profiles, partner agreements, and partner approval/suspension states belong to **M02 Partner Management**, not M01.
2. **Workforce Scheduling & HR Data:** Staff departments, technician skills, shifts, store assignments, and work allocation belong to **M08 Workforce Management**, not M01.
3. **No Additional Public Roles:** Technicians, support agents, store operators, warehouse staff, and quality staff are internal workforce job functions with scoped permissions—never public application roles.
4. **No Sensitive Claims in Tokens:** Access tokens must never contain Aadhaar/PAN values, KYC documents, or passwords.

---

## 2. Domain Model & State Transitions

### 2.1 Core Aggregates & Rules

- **`UserAccount`:** Core identity record (unique email/phone, hashed password, account status, `isInternalStaff` flag).
- **`RoleAssignment`:** Links a `UserAccount` to one or more public roles (`ADMIN`, `BUYER`, `PARTNER`). Multi-role assignment requires explicit approval rules (`OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`).
- **`PermissionGrant`:** Fine-grained permissions assigned either directly or via permission templates/workforce job functions (e.g., `REPAIR_JOB_UPDATE`, `INVENTORY_ADJUST`, `KYC_REVIEW`, `REFUND_APPROVE`).
- **`RefreshSession`:** Tracks active refresh token families, device metadata, expiry, and revocation status.
- **`AuditLog`:** Immutable security audit trail for logins, role/permission grants, account locks, and revocations.

### 2.2 Account Lifecycle State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> PENDING_VERIFICATION: User registers
    PENDING_VERIFICATION --> ACTIVE: Email/Phone OTP verified
    ACTIVE --> SUSPENDED: Admin suspends or security lock
    SUSPENDED --> ACTIVE: Admin reactivates
    ACTIVE --> DEACTIVATED: User/Admin deactivates (revokes sessions)
    SUSPENDED --> DEACTIVATED: Admin deactivates
    DEACTIVATED --> [*]
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

**Database / Schema Ownership:** `revocart_identity` (isolated PostgreSQL database/schema owned solely by M01).

### 3.1 ER Diagram

```mermaid
erDiagram
    user_accounts ||--o{ user_roles : "has"
    user_accounts ||--o{ user_permissions : "granted"
    user_accounts ||--o{ refresh_sessions : "owns"
    user_accounts ||--o{ identity_audit_logs : "subject"
    roles ||--o{ user_roles : "assigned"
    roles ||--o{ role_permissions : "contains"
    permissions ||--o{ role_permissions : "mapped"
    permissions ||--o{ user_permissions : "granted"

    user_accounts {
        uuid id PK
        varchar email UK
        varchar phone UK
        varchar password_hash
        varchar full_name
        varchar account_status
        boolean is_internal_staff
        int token_version
        timestamptz created_at
        timestamptz updated_at
    }
    roles {
        uuid id PK
        varchar code UK
        varchar description
    }
    permissions {
        uuid id PK
        varchar code UK
        varchar module_scope
    }
    refresh_sessions {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        varchar family_id
        boolean revoked
        timestamptz expires_at
        timestamptz created_at
    }
```

### 3.2 Core Tables & Constraints

| Table | Key Columns & Constraints | Purpose |
|---|---|---|
| `user_accounts` | `id UUID PK`, `email VARCHAR(255) UNIQUE`, `phone VARCHAR(20) UNIQUE`, `password_hash VARCHAR(255) NOT NULL`, `account_status VARCHAR(32) NOT NULL`, `is_internal_staff BOOLEAN NOT NULL DEFAULT FALSE`, `token_version INT NOT NULL DEFAULT 0`, `created_at`, `updated_at` | Authoritative identity record; `token_version` enables instant session invalidation on permission/status change. |
| `roles` | `id UUID PK`, `code VARCHAR(32) UNIQUE NOT NULL` (`ADMIN`, `BUYER`, `PARTNER`), `description` | Public role catalog. |
| `user_roles` | `user_id UUID FK`, `role_id UUID FK`, `assigned_by UUID`, `assigned_at TIMESTAMPTZ`, `PRIMARY KEY (user_id, role_id)` | User-to-public-role assignments. |
| `permissions` | `id UUID PK`, `code VARCHAR(100) UNIQUE NOT NULL`, `module_scope VARCHAR(32) NOT NULL`, `description` | Fine-grained authorization catalog. |
| `role_permissions` & `user_permissions` | `(role_id, permission_id)` and `(user_id, permission_id, location_scope UUID NULL)` | Role defaults and scoped staff/admin grants (supports optional `location_scope` for store/warehouse-bound staff). |
| `refresh_sessions` | `id UUID PK`, `user_id UUID FK`, `token_hash VARCHAR(255) UNIQUE NOT NULL`, `family_id UUID NOT NULL`, `revoked BOOLEAN NOT NULL`, `expires_at TIMESTAMPTZ NOT NULL` | Supports refresh-token rotation and reuse detection. |
| `identity_audit_logs` | `id UUID PK`, `actor_id UUID`, `target_user_id UUID`, `action VARCHAR(64)`, `metadata JSONB`, `correlation_id VARCHAR(64)`, `created_at` | Security audit history. |
| `outbox_events` | `id UUID PK`, `aggregate_id VARCHAR(64)`, `event_type VARCHAR(100)`, `payload JSONB`, `status VARCHAR(20)`, `created_at` | Transactional Outbox for Kafka. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_identity_tables.sql` — `user_accounts`, `roles`, `permissions`, `user_roles`, `role_permissions`, `user_permissions`, indexes.
- `V2__init_sessions_and_audit.sql` — `refresh_sessions`, `identity_audit_logs`, `outbox_events`.
- `V3__seed_public_roles_and_base_permissions.sql` — Seeds `ADMIN`, `BUYER`, `PARTNER` roles and baseline module permissions.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

*Note: Per Section 18.1, concrete endpoints and DTOs are proposed baselines awaiting approval.*

### 4.1 Endpoints

| Method | Path | Caller / Permission | Idempotency | Description |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Public | Recommended | Register a `BUYER` (or initiate `PARTNER` user registration). |
| `POST` | `/api/v1/auth/login` | Public (Rate-limited) | No | Authenticate via email/phone + password; issues access & refresh tokens. |
| `POST` | `/api/v1/auth/otp/request` | Public (Rate-limited) | Recommended | Request OTP verification (delegates SMS/Email via M09). |
| `POST` | `/api/v1/auth/otp/verify` | Public (Rate-limited) | No | Verify OTP and activate/authenticate account. |
| `POST` | `/api/v1/auth/token/refresh` | Public (Refresh token) | No | Rotate refresh token and issue new access token. |
| `POST` | `/api/v1/auth/logout` | Authenticated | No | Revoke current refresh session. |
| `GET` | `/api/v1/users/me` | Authenticated | No | Return caller's safe profile, roles, and active permissions. |
| `POST` | `/api/v1/admin/staff-users` | `ADMIN` (`IDENTITY_STAFF_CREATE`) | `Idempotency-Key` | Provision an internal staff identity linked to M08 Workforce. |
| `PUT` | `/api/v1/admin/users/{userId}/permissions` | `ADMIN` (`IDENTITY_PERM_MANAGE`) | No | Update user permissions/roles and increment `token_version`. |
| `POST` | `/api/v1/admin/users/{userId}/status` | `ADMIN` (`IDENTITY_USER_STATUS`) | No | Activate, suspend, or deactivate user and revoke active sessions. |
| `GET` | `/api/v1/auth/.well-known/jwks.json` | Public / Internal | No | Expose public signing keys for JWT validation (`PROPOSED`). |

### 4.2 Key DTO Contracts (`PROPOSED — REQUIRES APPROVAL`)

**`RegisterRequest`:**
```json
{
  "fullName": "Aarav Sharma",
  "email": "aarav@example.com",
  "phone": "+919876543210",
  "password": "StrongPassword!123",
  "requestedRole": "BUYER"
}
```
*Validation:* Valid email or E.164 phone; password strength rules (`OPEN DECISION`); `requestedRole` restricted to `BUYER` or `PARTNER` on self-registration (`ADMIN` cannot self-register).

**`AuthTokenResponse`:**
```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<opaque-or-jwt-refresh>",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "user": {
    "userId": "0193f1a2-...",
    "roles": ["BUYER"],
    "isInternalStaff": false
  }
}
```

### 4.3 Module Error Codes (`PROPOSED — REQUIRES APPROVAL`)

- `AUTH_INVALID_CREDENTIALS` (`401`)
- `AUTH_ACCOUNT_SUSPENDED` (`403`)
- `AUTH_ACCOUNT_DEACTIVATED` (`403`)
- `AUTH_OTP_INVALID_OR_EXPIRED` (`400`)
- `AUTH_REFRESH_TOKEN_REUSE_DETECTED` (`401` — revokes entire token family)
- `IDENTITY_DUPLICATE_EMAIL_OR_PHONE` (`409`)

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `UserAccountRegistered` (`revocart.identity.account-status.v1`) -> Consumed by M09 (welcome/verification notification).
  - `UserAccountStatusChanged` (`revocart.identity.account-status.v1`) -> Consumed by M02 (suspend partner access if user deactivated), M08 (deactivate staff operational eligibility), M09.
  - `UserPermissionsChanged` (`revocart.identity.account-status.v1`) -> Consumed by Gateway/Services if cache eviction is used.
- **Events Consumed:**
  - `StaffOffboarded` (from M08) -> Triggers staff permission revocation or account deactivation (`PROPOSED — REQUIRES APPROVAL`).

---

## 6. Security, Observability & Failure Recovery

- **Password Hashing:** Adaptive hashing via Spring Security `PasswordEncoder` (Argon2id or BCrypt `PROPOSED — REQUIRES APPROVAL`).
- **Rate Limiting:** Redis-backed sliding window on `/login`, `/otp/request`, `/otp/verify`, and password reset endpoints.
- **Session Revocation:** On suspension, deactivation, or permission change, increment `token_version`, revoke `refresh_sessions` in PostgreSQL, and push revoked `userId`/`jti` marker to Redis for immediate gateway/service enforcement (`PROPOSED — REQUIRES APPROVAL`).
- **PII Redaction:** Passwords, OTPs, and refresh tokens must never appear in logs, metrics, or Kafka events.

---

## 7. Test Plan & Open Decisions

### 7.1 Required Test Scenarios

- Registration duplicate email/phone returns `409 Conflict`.
- Self-registration attempting `ADMIN` role rejected with `400` / `403`.
- Login rate limit triggers `429 Too Many Requests`.
- Refresh token rotation succeeds once; replaying a rotated refresh token triggers family revocation (`401`).
- Suspending/deactivating user immediately invalidates refresh flow and blocks protected actions.
- Staff permissions enforce `location_scope` where applicable.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Identity Provider Choice | Custom Spring Security JWT Authorization Server vs. external OIDC IdP (e.g., AWS Cognito / Keycloak). |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Multi-Role Policy | Exact business rules governing when a single user may hold both `BUYER` and `PARTNER` (or `ADMIN`) roles simultaneously. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Password & OTP Policy | Minimum password complexity, OTP length/TTL, max failed attempts, and lockout duration. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Token TTLs & Claims | Exact access token TTL, refresh token TTL, and whether Gateway validates JWTs locally via JWKS or introspects. |
| `PROPOSED — REQUIRES APPROVAL` | Schema & API Contract | PostgreSQL DDL (`user_accounts`, `refresh_sessions`), `token_version` invalidation pattern, and `/api/v1/auth/**` endpoints. |

---

## 8. Permission-Code Authorization Model (Implemented)

Method security is enabled in `SecurityConfig` (`@EnableMethodSecurity`). Every admin endpoint has an explicit `@PreAuthorize` permission check in addition to the URL rule `/api/v1/admin/**` → `hasRole('ADMIN')`.

### 8.1 Naming Convention

- Format: `IDENTITY_<AREA>_<ACTION>`, uppercase, underscore separated.
- Module scope is `M01`; other modules use their own prefix and scope (e.g. `ORDER_READ` in M06).
- One code per operation. Do not reuse a generic code for several endpoints.
- Codes are seeded by Flyway (`V3`, `V5`). The database is the source of truth; code never invents a code at runtime.

### 8.2 Admin Endpoints and Required Codes

| Method | Path | Permission code |
|---|---|---|
| `POST` | `/api/v1/admin/staff-users` | `IDENTITY_STAFF_CREATE` |
| `PUT` | `/api/v1/admin/users/{userId}/permissions` | `IDENTITY_PERM_MANAGE` |
| `POST` | `/api/v1/admin/users/{userId}/status` | `IDENTITY_USER_STATUS` |
| `GET` | `/api/v1/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_READ` |
| `PUT` | `/api/v1/admin/roles/{roleCode}/permissions` | `IDENTITY_ROLE_PERM_MANAGE` |

### 8.3 Behavior

- No token, invalid token, or revoked token → `401` with code `UNAUTHORIZED`.
- Valid token without the `ADMIN` role, or without the endpoint permission → `403` with code `FORBIDDEN`.
- PUBLIC endpoints (`/register`, `/login`, `/otp/**`, `/token/refresh`, `/jwks.json`) stay open as before.
- `LOGIN`/`OTP` rate limiting and immediate token revocation are unchanged.
- A permission or role change that would leave no active administrator with `IDENTITY_ROLE_PERM_MANAGE` returns `409` with code `IDENTITY_ADMIN_LOCKOUT_PREVENTED` (section 11).

### 8.4 Token Integration

The access token `permissions` claim is the union of:

1. permissions mapped to the user's roles in `role_permissions`;
2. permissions granted directly to the user in `user_permissions`.

The set is deduplicated and sorted. The client never supplies permissions. `IdentityJwtAuthenticationConverter` turns each entry into a granted authority, so `@PreAuthorize("hasAuthority('CODE')")` works.

A role mapping change increments `token_version` for every user with that role and revokes their refresh sessions. Old access tokens then fail validation immediately.

---

## 9. Role-Permission Mapping (Implemented)

### 9.1 Database Relationship

```text
roles (id, code)
  └── role_permissions (role_id, permission_id)   PK (role_id, permission_id)
        └── permissions (id, code, module_scope)
```

- `role_permissions` has composite primary key `(role_id, permission_id)`, so a duplicate mapping cannot exist.
- Foreign keys to `roles` and `permissions` prevent invalid references. The service also rejects unknown permission codes with `PERMISSION_NOT_FOUND` before writing.

### 9.2 Default Mappings (Flyway `V5`)

| Role | Default identity permissions |
|---|---|
| `ADMIN` | `IDENTITY_STAFF_CREATE`, `IDENTITY_PERM_MANAGE`, `IDENTITY_USER_STATUS`, `IDENTITY_ROLE_PERM_READ`, `IDENTITY_ROLE_PERM_MANAGE` |
| `BUYER` | none |
| `PARTNER` | none |

Migration is repeatable on an existing database: permission inserts use `ON CONFLICT (code) DO NOTHING`, mapping inserts use `ON CONFLICT (role_id, permission_id) DO NOTHING`.

`OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE:` default business permissions for `BUYER` and `PARTNER` (for example order or partner API access) are not defined in the module documents. They stay empty until business policy is approved.

---

## 10. First-Admin Bootstrap (Implemented)

There is no seeded administrator and no public endpoint. An operator runs the service once with the `--bootstrap-admin` flag and credentials in environment variables. The process exits after the attempt.

### 10.1 Environment Variables

| Variable | Required | Meaning |
|---|---|---|
| `REVOCART_BOOTSTRAP_ADMIN_EMAIL` | yes | Unique email of the first administrator |
| `REVOCART_BOOTSTRAP_ADMIN_PASSWORD` | yes | 8–128 characters; stored only as a BCrypt hash |
| `REVOCART_BOOTSTRAP_ADMIN_FULL_NAME` | no | Defaults to `RevoCart Administrator` |

### 10.2 Windows (PowerShell)

```powershell
$env:REVOCART_BOOTSTRAP_ADMIN_EMAIL = "admin@revocart.example"
$env:REVOCART_BOOTSTRAP_ADMIN_PASSWORD = "<strong-password>"
$env:REVOCART_BOOTSTRAP_ADMIN_FULL_NAME = "RevoCart Administrator"

java -jar services/revocart-identity-service/target/revocart-identity-service-0.1.0-SNAPSHOT.jar `
  --bootstrap-admin --server.port=0

Remove-Item Env:REVOCART_BOOTSTRAP_ADMIN_EMAIL, Env:REVOCART_BOOTSTRAP_ADMIN_PASSWORD, Env:REVOCART_BOOTSTRAP_ADMIN_FULL_NAME
```

### 10.3 Linux / macOS

```bash
export REVOCART_BOOTSTRAP_ADMIN_EMAIL="admin@revocart.example"
read -rs REVOCART_BOOTSTRAP_ADMIN_PASSWORD && export REVOCART_BOOTSTRAP_ADMIN_PASSWORD
export REVOCART_BOOTSTRAP_ADMIN_FULL_NAME="RevoCart Administrator"

java -jar services/revocart-identity-service/target/revocart-identity-service-0.1.0-SNAPSHOT.jar \
  --bootstrap-admin --server.port=0

unset REVOCART_BOOTSTRAP_ADMIN_EMAIL REVOCART_BOOTSTRAP_ADMIN_PASSWORD REVOCART_BOOTSTRAP_ADMIN_FULL_NAME
```

Use `--server.port=0` so the command cannot clash with a running instance.

### 10.4 Rules Enforced by the Command

- Refused when any user already has the `ADMIN` role. It cannot reset or replace an existing administrator.
- Refused when the email is already registered.
- Runs in one transaction and takes the PostgreSQL advisory lock `pg_advisory_xact_lock` first, so two concurrent attempts create exactly one administrator.
- Password is hashed with the configured `PasswordEncoder` (BCrypt).
- Assigns the `ADMIN` role; permissions arrive through the `ADMIN` role mapping.
- Writes an `ADMIN_BOOTSTRAPPED` row to the append-only `identity_audit_logs` table.
- Logs the new `userId` only. It never logs the email password, hash, or JWT keys.
- Exit code `0` = created, `1` = refused or failed.

### 10.5 Verify the Result

1. Log line: `Administrator bootstrap finished successfully. userId=...`
2. Database:

```sql
SELECT u.id, u.email, u.account_status, r.code
FROM user_accounts u
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id
WHERE r.code = 'ADMIN';

SELECT action, target_user_id, created_at
FROM identity_audit_logs
WHERE action = 'ADMIN_BOOTSTRAPPED';
```

3. API: call `POST /api/v1/auth/login` with the bootstrap email and password, then `GET /api/v1/admin/roles/ADMIN/permissions` with the returned bearer token. A `200` response shows the token permissions reached the security context.

### 10.6 Troubleshooting

| Message | Cause | Fix |
|---|---|---|
| `Administrator email is missing.` | Variable not set in the same shell | Export it again, then rerun |
| `Administrator email is not valid.` | Bad format | Use `name@domain.tld` |
| `Administrator password must be between 8 and 128 characters.` | Too short or too long | Choose a stronger password |
| `An administrator account already exists. Bootstrap refused.` | Bootstrap already done | Use normal admin APIs; do not delete audit rows |
| `An account with this email already exists. Bootstrap refused.` | Email taken by a buyer/partner/staff account | Use a different email |
| `ADMIN role is not configured.` | Flyway not applied or wrong database | Check `spring.datasource.url` and run migrations |
| Database connection error | PostgreSQL not running | Start `docker compose -f docker/docker-compose.yml up -d postgres` |

---

## 11. Administrator Lockout Prevention (Implemented)

An administrator can no longer remove the last way to manage role permissions.

### 11.1 Rule

After any of these changes, at least one `ACTIVE` user with the `ADMIN` role must still hold `IDENTITY_ROLE_PERM_MANAGE`, either through role mappings or a direct grant:

- replace role permissions (`PUT /api/v1/admin/roles/{roleCode}/permissions`);
- replace a user's roles and permissions (`PUT /api/v1/admin/users/{userId}/permissions`);
- suspend or deactivate a user (`POST /api/v1/admin/users/{userId}/status`).

The check counts every active administrator, not only the caller. It reads the database after the change is flushed inside the same transaction. If no administrator keeps the permission, the transaction rolls back and the API returns `409` with code `IDENTITY_ADMIN_LOCKOUT_PREVENTED`.

### 11.2 Concurrency

Permission-management writes take the PostgreSQL transaction advisory lock `pg_advisory_xact_lock` before they change data. Two concurrent requests cannot each rely on the other's permissions and remove both.

### 11.3 Audit

Rejected operations are written in a separate transaction, so the record survives the rollback:

| Action | When |
|---|---|
| `ROLE_PERMISSIONS_UPDATE_REJECTED` | Role mapping change blocked |
| `USER_PERMISSIONS_UPDATE_REJECTED` | User grant change blocked |
| `USER_STATUS_UPDATE_REJECTED` | Suspension or deactivation blocked |

Metadata contains `reason=ADMIN_LOCKOUT_PREVENTED`, the role code or user id, and the requested status. No credentials are stored.

**Approved decision:** the guard protects `IDENTITY_ROLE_PERM_MANAGE` only. This code can restore every other permission, so it is the only one that can cause a full lockout. Other codes get no separate guard.

There is no account-deletion endpoint. Administrators are deactivated (`POST /api/v1/admin/users/{userId}/status`), and the guard blocks that change when it would remove the last manager. Audit rows are never deleted.

---

## 12. V5 Migration Upgrade Validation

`FlywayUpgradeIT` runs against PostgreSQL 17 with Flyway itself:

1. migrate to version `4` (the schema before V5);
2. insert representative data: two users (`BUYER`, `PARTNER`), their `user_roles`, one direct `user_permissions` grant, one pre-existing `ADMIN` → `IDENTITY_STAFF_CREATE` mapping, one `BUYER` → `ORDER_READ` mapping;
3. migrate to the latest version (V5 applied).

Verified results:

| Check | Result |
|---|---|
| Roles, users, `user_roles`, `user_permissions` counts | unchanged |
| Permissions count | 38 → 40 (only the two new codes) |
| `role_permissions` count | +4 (the pre-existing `STAFF_CREATE` mapping was not duplicated) |
| `ADMIN` mappings | exactly the five `IDENTITY_*` codes |
| `BUYER` mapping | `ORDER_READ` preserved |
| Duplicate mappings | none (`ON CONFLICT` handled the existing row) |
| Orphan foreign keys | none |
| `flyway_schema_history` | V5 row `success = true`, no failed rows |
| Invalid foreign key insert | rejected by the database |

Failure behaviour is tested on a second database. A trigger blocks inserts into `role_permissions`; V5 then fails. After the failure:

- no new permission rows exist;
- `role_permissions` is empty;
- schema history still records V4 as the current success and has no successful V5 row;
- after dropping the trigger, `repair()` and `migrate()` apply V5 cleanly.

Note: the Flyway version in this project did not persist a `success = false` history row for the rolled-back transaction. The absence of a successful V5 row is the recorded evidence.

---

## 13. Redis Token-Version Writer Removal

The writer `publishTokenVersionMarker` was removed from `AdminIdentityServiceImpl`.

- A repository-wide search found no reader for `revocart:m01:token-version:*`.
- Token revocation uses `AccountStateTokenValidator`, which compares the `tokenVersion` claim with `user_accounts.token_version` in PostgreSQL on each protected request.
- Redis stays in the service because the login/OTP rate limiter uses `StringRedisTemplate`. No Redis configuration or dependency was removed.
- Immediate revocation remains covered by `IdentityAuthFlowIT` (suspension) and `AdminBootstrapIT` (role-permission change).

---

## 14. BUYER and PARTNER Permission Decisions

| Operation | BUYER | PARTNER | Reason |
|---|---|---|---|
| Register, login, OTP, refresh, JWKS | public | public | No token or permission needed; existing rules unchanged |
| `GET /api/v1/users/me`, `POST /api/v1/auth/logout` | authenticated | authenticated | No permission code is defined for self-service identity; a valid token is sufficient |
| All `/api/v1/admin/**` operations | not granted | not granted | Administrative permissions are `IDENTITY_*` and belong to `ADMIN` |

Decision: no identity permission mappings are seeded for `BUYER` or `PARTNER`. `RolePermissionSeedTest` asserts both roles stay empty. This matches the current API responsibilities.

**Approved decision:** business permissions for buyers or partners (orders, partner supply, and similar) belong to their own modules. Module 01 does not define or seed them. Each module adds its own codes and role defaults with its own migration when that API exists.

---

## 15. Security Regression Results

All rows were executed in this repository with `clean verify` and Testcontainers PostgreSQL 17. Docker must be running for the integration tests.

| Area | Check | Test |
|---|---|---|
| Auth | Login issues tokens | `AuthServiceImplTest.loginIssuesAccessAndRefreshTokens`, `IdentityAuthFlowIT` |
| Auth | Refresh rotation | `AuthServiceImplTest.refreshRotatesTokenWithinSameFamily` |
| Auth | Refresh replay revokes family | `AuthServiceImplTest.replayedRefreshTokenRevokesWholeFamily` |
| Auth | Refresh expiry | `AuthServiceImplTest.expiredRefreshTokenIsRejectedAndRevoked` |
| Auth | Logout all sessions | `AuthServiceImplTest.logoutCanRevokeEverySessionOfTheUser` |
| Auth | Single-session logout | `IdentityAuthFlowIT.singleSessionLogoutRevokesOnlyThatRefreshToken` |
| Auth | OTP verify activates account | `AuthServiceImplTest.otpVerificationActivatesPendingAccountAndIssuesTokens` |
| Auth | Login rate limit 429 | `AuthRateLimitIT.repeatedLoginAttemptsReturn429` |
| Auth | OTP rate limit 429 | `AuthRateLimitIT.repeatedOtpRequestsReturn429` |
| Auth | Password reset | Not added; approved decision (section 15) |
| Authz | URL role guard | `AdminControllerTest.nonAdminCallerIsForbidden` |
| Authz | Permission method guard | `AdminControllerTest.adminWithoutRequiredPermissionIsForbidden` |
| Authz | 401 / 403 responses | `AdminControllerTest`, `UserControllerTest`, `AdminBootstrapIT` |
| Authz | Role defaults reach token | `AdminBootstrapIT.adminTokenCarriesPermissionsAndPassesMethodSecurity` |
| Authz | Direct grants merge without duplicates | `AuthServiceImplTest.loginMergesRoleDefaultsWithDirectGrantsWithoutDuplicates` |
| Authz | Role change revokes tokens | `AdminBootstrapIT.rolePermissionChangeRevokesExistingTokens` |
| Authz | Lockout prevention + concurrency | `AdminLockoutIT` (4 tests) |
| Authz | Location scope enforcement | Stored only; approved decision (section 15) |
| Bootstrap | Success, refusal, concurrency, hashing, audit | `AdminBootstrapIT`, `AdminBootstrapServiceTest`, `AdminBootstrapRunnerTest` |
| Audit | Append-only table | `AuditLogImmutabilityTest` |
| Audit | Accepted and rejected permission changes recorded | `AdminLockoutIT`, `RolePermissionServiceImplTest` |
| API | Validation and status codes | `AuthControllerTest`, `AdminControllerTest`, `UserControllerTest` |
| API | OpenAPI lists admin endpoints | `AdminBootstrapIT.openApiDocumentListsTheAdminEndpoints` |
| API | OpenAPI documents error responses | `AdminBootstrapIT.openApiDocumentListsTheAdminEndpoints` (checks `ErrorResponse` and `IDENTITY_ADMIN_LOCKOUT_PREVENTED`) |

### 15.1 Approved Decisions

| Item | Decision | Reason |
|---|---|---|
| `location_scope` | No enforcement. The value stays on direct grants and is returned in the profile. | No endpoint carries a location context, so any rule would be invented. Revisit when an API accepts a location. |
| Password reset | No reset endpoints. | The approved API contract has none. Login, OTP, and refresh cover account recovery for now. |
| Administrator removal | Deactivate only. There is no delete endpoint, and audit rows are kept. | Deactivation is already guarded, so the last manager cannot be removed. An audit trail must stay complete. |
| Lockout guard scope | One check for `IDENTITY_ROLE_PERM_MANAGE`. | This code can restore every other permission. |

These decisions are accepted gaps, not hidden behavior. Each one needs a new migration and API change if it is reversed.

The OpenAPI document now lists the documented error responses (`400`, `401`, `403`, `404`, `409`, `429`) per endpoint, all with the `ErrorResponse` schema. The test above checks that the schema and the lockout code appear in `/v3/api-docs`.

---

## 16. Startup Database Configuration

### 16.1 Root Cause of the SCRAM Startup Failure

`application.yml` had `spring.datasource.password: ${POSTGRES_PASSWORD:}`. When no Spring profile was active, `application-local.yml` did not load, so the local password default was missing. Spring then passed an empty password to PostgreSQL. PostgreSQL uses SCRAM authentication and rejected the connection with `The server requested SCRAM-based authentication, but no password was provided.` Flyway uses the same datasource, so migration startup failed first.

### 16.2 Configuration Rules

- `spring.profiles.default: local` in `application.yml` activates the `local` profile when no profile is set (for example, an IntelliJ run configuration). Set `SPRING_PROFILES_ACTIVE` or `--spring.profiles.active` to select another profile in other environments.
- `application.yml` requires `POSTGRES_PASSWORD` with no default. A non-local profile without this variable fails at startup with an unresolved placeholder instead of sending an empty password.
- `application-local.yml` keeps the existing local default `revocart_local_change_me`, which matches `docker/docker-compose.yml`. Set `POSTGRES_PASSWORD` to override it.
- Flyway inherits the datasource URL, user, and password. There is no separate `spring.flyway.password` or `SPRING_FLYWAY_PASSWORD`.
- Eureka settings stay in `application-local.yml`. Eureka errors do not cause the PostgreSQL authentication failure.

### 16.3 Run Commands

```bash
# Uses the local profile by default; local password matches Docker Compose
./mvnw -o -pl services/revocart-identity-service spring-boot:run

# Explicit profile and password override
SPRING_PROFILES_ACTIVE=local POSTGRES_PASSWORD=<local-db-password> \
  java -jar services/revocart-identity-service/target/revocart-identity-service-0.1.0-SNAPSHOT.jar
```

For a native PostgreSQL instance with a different password, set `POSTGRES_PASSWORD` in the run configuration or shell. Ensure the `revocart` role and the `revocart_identity` database exist.
