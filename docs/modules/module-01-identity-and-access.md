# Module 01 — Identity & Access Management

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 1 — Platform Foundation  
**Reconciled Proposed Service(s):** #1 Identity and Access Service (`revocart-identity-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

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
