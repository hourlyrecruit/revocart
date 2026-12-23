# RevoCart Backend (`revocart-backend`)

**Status (documentation verified 2026-12-15):** This repository contains the implemented **backend source baseline** for the finalized RevoCart business model — **9 active business modules (M01, M03–M10) and 2 infrastructure applications** — plus an expanded set of approved business and technical requirements that are **not fully implemented**. See `docs/traceability/REQUIREMENTS_TRACEABILITY.md` for requirement-by-requirement status and evidence.

> **Verification statement:** This documentation update was static and read-only. No automated tests, Maven builds, Testcontainers, API tests, or microservices were executed for it; all execution status is **`NOT VERIFIED`**. Historical verification results from the prior audit are labeled below and must not be read as a fresh verification.
>
> **Phase A / Phase B / Phase C status note (2026-12-15/16):** Prior audit evidence recorded `BUILD SUCCESS` (200 tests) but also runtime blockers: reporting failed startup (`RestClient.Builder` missing), catalog `/actuator/health` is DOWN, purchase payments are simulated/direct-recorded, and several API error-contract defects exist. Phase C added an explicit reporting `RestClient.Builder` bean and implemented the approved OD-08 inventory direction at source level (M04 stock authority, reservations, store mapping, transfers); runtime remains `NOT VERIFIED`. See `docs/audit/PRODUCTION_READINESS.md`, `docs/audit/COMPLETE_BACKEND_AUDIT.md`, `docs/audit/EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md`, and `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md`.

**Stack:** Java 25 (LTS), Spring Boot 4.1.3, Spring Cloud 2025.1.5 (Oakwood), Spring Security (Boot-managed 7.x starter line), Springdoc OpenAPI 3.2.0, PostgreSQL 17, Flyway, Apache Kafka 3.9, Redis, Elasticsearch and MinIO (local infrastructure containers; Elasticsearch and MinIO are not used for business functionality in current code).

**Module and expanded-scope summary**

| Category | Count | Status |
|---|---:|---|
| Infrastructure applications | 2 | `IMPLEMENTED` baseline — `revocart-eureka`, `revocart-gateway` |
| Active business modules | 9 | `PARTIALLY IMPLEMENTED` against expanded approved scope (baseline exists for M01, M03–M10) |
| Retired module | 1 | M02 Partner Procurement removed from build, runtime, config, and source tree |
| Prior audit build result (historical) | — | `.\mvnw.cmd clean verify` — `BUILD SUCCESS`, 200 tests, 0 failures/errors/skipped (not re-run for this documentation update) |
| Execution status for this audit/doc pass | — | `NOT VERIFIED` |

“Baseline” means the finalized-model source baseline exists and the prior audit recorded a green automated build; it does **not** mean the expanded scope is complete or production-ready. Planned/partial capabilities, implementation conflicts, and open business decisions are tracked in `docs/traceability/REQUIREMENTS_TRACEABILITY.md` and the architecture/module docs.

---

## 1. Finalized Business Model

RevoCart is a single retailer that owns its inventory, not a multi-vendor marketplace.

- **Public roles are strictly `ADMIN` and `BUYER`.**
  - `ADMIN` manages customers, catalog, inventory, selling requests/appointments, orders, payments, support, and reporting.
  - `BUYER` buys products and sells used mobiles through the **same account**. There is no separate seller, partner, agent, warehouse, inspection, store-manager, delivery-partner, or supplier login/portal.
  - Approved expanded scope defines **Super Admin as an `ADMIN` privilege flag**, not a separate role. Current code does not implement a Super Admin flag (`PLANNED`; `OPEN BUSINESS DECISION` on semantics).
- **Buying (baseline):** `BUYER` browses catalog → cart → checkout → order → payment → fulfillment. Current purchase payments are simulated; approved expanded scope requires Razorpay online payments (`SELECTED`; integration `PLANNED`) and COD (`PLANNED`).
- **Customer used-mobile acquisition (approved expanded scope):** `BUYER` submits a selling request with **product photos only** and device details (home visit or store visit) → `ADMIN` reviews/contacts/schedules appointment → **mandatory physical inspection** → **face-to-face pricing** → **in-person payment recording** → collection → `COMPLETED` → device intake into inventory. Completed acquisition records must be immutable. There must be **no online offer/counter-offer workflow**.
  - **Status (2026-12-16):** online offer/accept/decline endpoints and statuses have been removed; acquisition pricing is face-to-face only. Acquisition uploads now accept product photos only (JPEG/PNG/WebP); `DOCUMENT`/PDF uploads are rejected. Remaining conflicts: local filesystem storage (private S3 staged), completed-record immutability, and synchronous intake transaction risk.
- **External supplier purchasing is offline:** `External Supplier → RevoCart Team → Physical Product Receipt → Admin Inventory Entry → Quality Approval → Product Availability`. Suppliers are external business entities and never register or authenticate. Supplier master data, purchase orders, supplier payments, and reconciliation are not implemented (`PLANNED`).
- **Inventory gating (baseline):** serialized devices are tracked by IMEI/serial in inventory and only become sellable (`AVAILABLE`) after inspection, required quality checks, required refurbishment, catalog linking, and admin approval. Non-serialized products use M04 quantity stock (`on_hand`/`reserved`) instead. `USED` is an intake condition only; customer-facing product types are `NEW` and `REFURBISHED`.

The **Partner Procurement Service has been removed** from the Maven build, gateway routes, Docker/Postgres setup, Eureka configuration, source tree, environment template, and IDE configuration. Historical identity migrations V1/V3/V5 retain pre-existing legacy references for Flyway immutability; V8 removes the legacy `PARTNER` role and migrates any assignments to `BUYER`.

---

## 2. Architecture & Module Map

This multi-module Maven repository has **2 infrastructure applications** and **9 business services** (MODULE 02 / partner procurement is retired).

### Infrastructure (`infrastructure/`)

| Application | Port | Responsibility |
|---|---:|---|
| `revocart-eureka` | `8761` | Local Spring Cloud Netflix Eureka service registry |
| `revocart-gateway` | `8080` | Spring Cloud Gateway (WebFlux), JWT resource server, routing, rate limiting, identity header propagation |

### Business Services (`services/`)

| Module | Artifact / `spring.application.name` | Port | PostgreSQL database | Responsibility | Expanded scope |
|---|---|---|---:|---|---|---|
| **M01** | `revocart-identity-service` | `8081` | `revocart_identity` | Authentication/OTP/JWT/refresh/logout, profiles, `ADMIN`/`BUYER` roles and permissions, staff users, customer listing, outbox administration, internal identity stats | `PARTIALLY IMPLEMENTED` |
| **M03** | `revocart-catalog-search-service` | `8083` | `revocart_catalog_search` | Master product catalog (`NEW`/`REFURBISHED` public listings), categories/brands, admin product management, internal product lookup (no stock authority) | `PARTIALLY IMPLEMENTED` |
| **M04** | `revocart-inventory-refurb-service` | `8084` | `revocart_inventory_refurb` | Authoritative stock (serialized + quantity), inventory locations/store mapping, supplier receipts, inspection/quality/refurbishment, availability, reservations/expiry, transfers, movement history, acquired-device intake | `PARTIALLY IMPLEMENTED` |
| **M05** | `revocart-pricing-checkout-service` | `8085` | `revocart_pricing_checkout` | Cart, checkout preview, order placement orchestration | `PARTIALLY IMPLEMENTED` |
| **M06** | `revocart-order-fulfillment-service` | `8086` | `revocart_order_fulfillment` | Buyer orders, cancellation, admin order management/status, internal order lookup/stats | `PARTIALLY IMPLEMENTED` |
| **M07** | `revocart-payment-service` | `8087` | `revocart_payments` | Purchase payments (simulated in current code), selling payout records, admin payment listing, internal selling-payment endpoints | `PARTIALLY IMPLEMENTED` |
| **M08** | `revocart-operations-service` | `8088` | `revocart_operations` | Stores/appointments, customer used-mobile selling requests & acquisition lifecycle, customer communication, acquisition history, internal stats | `PARTIALLY IMPLEMENTED` |
| **M09** | `revocart-support-notification-service` | `8089` | `revocart_support_notification` | Buyer support tickets, in-app notifications, admin support management, internal notification/stats endpoints | `PARTIALLY IMPLEMENTED` |
| **M10** | `revocart-reporting-service` | `8090` | `revocart_reporting` | Admin-only read-only analytics aggregation/overview across owning-service internal stats; prior audit found startup failure, source wiring repaired in Phase C (runtime `NOT VERIFIED`) | `PARTIALLY IMPLEMENTED` |

Ownership boundaries are strict: databases are isolated per service, there are no cross-service foreign keys or shared entities, and cross-service calls go through token-protected `/internal/v1/**` endpoints or public service APIs. Architecture and integration diagrams are in `docs/architecture/01`–`07`.

---

## 3. Local Prerequisites

- **JDK 25** (configured via `JAVA_HOME`). On this workstation: `C:\Users\jiten\.jdks\temurin-25`.
- **Docker Desktop / Docker Compose** for PostgreSQL (`5433`), Kafka (`9092`), Redis (`6379`), MinIO (`9000`/`9001`), Elasticsearch (`9200`).

---

## 4. Build & Test

PowerShell (this workstation):

```powershell
$env:JAVA_HOME = 'C:\Users\jiten\.jdks\temurin-25'
.\mvnw.cmd clean verify
```

Compile only:

```powershell
$env:JAVA_HOME = 'C:\Users\jiten\.jdks\temurin-25'
.\mvnw.cmd -DskipTests test-compile
```

Testcontainers-based integration tests require Docker. Only identity activates Maven Failsafe, so its 9 integration-test suites (41 tests) execute during `clean verify`; the eight non-identity `*ApplicationIT` classes are excluded from Surefire and are **not executed**. Unit/API security tests are present across modules. No JaCoCo/coverage plugin is configured. No GitHub Actions or other CI workflow exists, and Google Java Format is not configured.

**Prior audit verification result (historical, not re-run for this documentation update):** `BUILD SUCCESS` with **200 tests run, 0 failures, 0 errors, 0 skipped** — Eureka 1, Gateway 16, Identity 137 (96 unit + 41 Testcontainers integration tests), Catalog 3, Inventory 11, Pricing/Checkout 3, Orders 3, Payments 3, Operations 12, Support/Notifications 3, Reporting 8. Reporting's 8 tests pass despite its real startup failure; the eight non-identity `*ApplicationIT` classes are not executed by `clean verify`. **Execution status for the Phase A/Phase B audit: `NOT VERIFIED`.**

---

## 5. Local Startup Commands

### 5.1 Environment & Infrastructure

```powershell
Copy-Item .env.example .env -ErrorAction SilentlyContinue
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/docker-compose.yml ps
```

Local `.env` defaults: `POSTGRES_HOST=localhost`, `POSTGRES_PORT=5433`, `POSTGRES_USER=postgres`, `POSTGRES_PASSWORD=postgres`, `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`, `REDIS_HOST=localhost`, `REDIS_PORT=6379`.

### 5.2 One-Time Admin Bootstrap

There is no seeded admin account and no public bootstrap endpoint. Run identity once with the bootstrap flag; the process exits after the attempt:

```powershell
$env:JAVA_HOME = 'C:\Users\jiten\.jdks\temurin-25'
$env:REVOCART_BOOTSTRAP_ADMIN_EMAIL = 'admin@revocart.local'
$env:REVOCART_BOOTSTRAP_ADMIN_PASSWORD = 'ChangeMe-Admin-123!'
$env:REVOCART_BOOTSTRAP_ADMIN_FULL_NAME = 'RevoCart Admin'
.\mvnw.cmd -pl services/revocart-identity-service spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--bootstrap-admin --server.port=0"
```

### 5.3 Start Services

Start in this order (separate terminals). Profiles default to `local`; pass `local` explicitly for consistency. Ensure variables from `.env` are present in the shell, in particular `POSTGRES_PASSWORD=postgres`, or set them inline.

```powershell
$env:JAVA_HOME = 'C:\Users\jiten\.jdks\temurin-25'
$env:POSTGRES_HOST = 'localhost'; $env:POSTGRES_PORT = '5433'
$env:POSTGRES_USER = 'postgres'; $env:POSTGRES_PASSWORD = 'postgres'
$env:KAFKA_BOOTSTRAP_SERVERS = 'localhost:9092'
$env:REDIS_HOST = 'localhost'; $env:REDIS_PORT = '6379'

# 1. Eureka
.\mvnw.cmd -pl infrastructure/revocart-eureka spring-boot:run "-Dspring-boot.run.profiles=local"

# 2. Identity (M01)
.\mvnw.cmd -pl services/revocart-identity-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 3. Catalog (M03)
.\mvnw.cmd -pl services/revocart-catalog-search-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 4. Inventory (M04)
.\mvnw.cmd -pl services/revocart-inventory-refurb-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 5. Pricing/Checkout (M05)
.\mvnw.cmd -pl services/revocart-pricing-checkout-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 6. Orders (M06)
.\mvnw.cmd -pl services/revocart-order-fulfillment-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 7. Payments (M07)
.\mvnw.cmd -pl services/revocart-payment-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 8. Operations (M08)
.\mvnw.cmd -pl services/revocart-operations-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 9. Support/Notifications (M09)
.\mvnw.cmd -pl services/revocart-support-notification-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 10. Reporting (M10) - PRIOR AUDIT DEFECT (historical evidence): fails startup (missing RestClient.Builder bean); gateway analytics returns 503
.\mvnw.cmd -pl services/revocart-reporting-service spring-boot:run "-Dspring-boot.run.profiles=local"

# 11. Gateway (start last, after Eureka and services register)
.\mvnw.cmd -pl infrastructure/revocart-gateway spring-boot:run "-Dspring-boot.run.profiles=local"
```

Route traffic through gateway `http://localhost:8080`; Eureka dashboard: `http://localhost:8761`; Swagger UI: `http://localhost:8080/swagger-ui.html`.

Stop infrastructure (keep data):

```powershell
docker compose -f docker/docker-compose.yml down
```

---

## 6. Security Summary

- Public auth: `POST /api/v1/auth/register` (creates `BUYER` in `PENDING_VERIFICATION`), OTP request/verify (activates account and returns JWT), login, refresh, logout. In local profile the OTP request may include `devCode` (`REVOCART_OTP_EXPOSE_CODE=true`). OTP generation exists; actual email/SMS delivery adapters are not implemented (`PLANNED`).
- JWT access tokens are RS256 signed with JWKS publication; refresh sessions are hashed/rotated with reuse detection and logout revocation; `device_info` is stored. Prior audit finding: access tokens remain valid until expiry after logout/status revocation, and ephemeral signing keys are generated when PEM keys are unset.
- Gateway validates JWT, denies `/api/v1/internal/**`, guards `/api/v1/admin/**` with `ADMIN`, and strips client-supplied identity/internal headers (`X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token`) before propagating verified context.
- `BUYER` cannot access admin inventory, selling-request administration, orders admin, payment admin, support admin, user management, or reporting endpoints. `ADMIN` cannot use customer-only selling endpoints (`hasRole('BUYER')`).
- Customer-owned resources (orders, payments, selling requests, attachments, notifications, support tickets) enforce principal-derived ownership; cross-customer access returns not-found/forbidden without leaking existence.
- Internal `/internal/v1/**` endpoints require `X-Internal-Token` validated in constant time in internal controllers. Default local token: `revocart-local-internal-token` (override via `REVOCART_INTERNAL_TOKEN`). This shared static token is a local-development mechanism; stronger service-to-service auth is an open decision.
- **Expanded security requirements status:**
  - `IMPLEMENTED` baseline: `ADMIN`/`BUYER` roles, JWT/refresh/logout, identity append-only audit logs trigger, identity endpoint fine-grained permissions, auth rate limiting.
  - `PARTIALLY IMPLEMENTED`: password policy is BCrypt with length `8–128` only; granular permission checks are enforced only on identity admin endpoints, are not cached in Redis, and other services check role only; permanent audit logs exist only for `identity_audit_logs` at database level.
  - `PLANNED`: failed-login lockout (rate limiting is not account lockout), password complexity/breach policy, Super Admin privilege flag, permission groups with Redis caching, unified/cross-service audit guarantees.
  - `OPEN BUSINESS DECISION`: semantics of Super Admin privilege, permission groups/enforcement/cache, password/lockout policy.
- **Acquisition uploads (approved scope: product photos only):** implementation validates `IMAGE` attachment type and JPEG/PNG/WebP content types, stores files through a storage abstraction (`StorageService`). The default provider is local filesystem (`REVOCART_UPLOAD_DIR`, default `./data/uploads/acquisition`). MinIO or Supabase S3 can be enabled with `REVOCART_STORAGE_TYPE=s3`, `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, and separate `S3_PUBLIC_BUCKET` / `S3_PRIVATE_BUCKET` values. Public media uses the public bucket; acquisition photos and private media use the private bucket. Existing `S3_BUCKET`-only configurations remain supported as a legacy fallback. Authenticated download checks are preserved. `DOCUMENT`/PDF uploads are rejected.

---

## 7. Documentation

> **Frontend developers:** start with `docs/api/FRONTEND_API_GUIDE.md` — the frontend API guide. It explains the gateway base URL, authentication, request and response shapes, and the public endpoints.

| Guide | Purpose |
|---|---|
| `docs/api/FRONTEND_API_GUIDE.md` | Frontend API guide: base URL, auth, endpoints, request/response examples, and known gaps |
| `docs/architecture/02-api-security-and-integration-standards.md` | Backend API conventions, roles, gateway security, and internal contracts |

- `docs/architecture/01-architecture-overview-and-service-reconciliation.md` — architecture, module ownership, role model, retired M02, target-vs-current status, architecture/communication diagrams
- `docs/architecture/02-api-security-and-integration-standards.md` — API conventions, auth/roles, gateway/internal security, uploads, auth flow diagram, security gap register
- `docs/architecture/03-data-events-and-distributed-workflows.md` — DB ownership, migrations, integrations, state machines, transactions, database/Kafka diagrams
- `docs/architecture/04-developer-guide-testing-and-operations.md` — setup, tests, operations, troubleshooting, local infrastructure diagram, observability/CI status
- `docs/architecture/05-service-erds.md` — one ERD per service database (Mermaid)
- `docs/architecture/06-critical-workflow-sequence-diagrams.md` — critical workflow sequence diagrams (current implementation and documented gaps)
- `docs/architecture/07-data-flow-and-external-integrations.md` — data-flow documentation and planned external integration boundaries
- `docs/traceability/REQUIREMENTS_TRACEABILITY.md` — centralized requirements traceability matrix (status labels, evidence, conflicts, open decisions)
- `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md` — Phase C dependency-aware backlog, blockers, unblocked queue, and work log
- `docs/implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md` — OD-08 authoritative stock/reservations implementation plan and pending settings
- `docs/audit/EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md` — archived Phase A static read-only audit report
- `docs/modules/module-*.md` — per-module implemented baseline + expanded requirements alignment (M02 file removed with retired service)
- `docs/development/` — JWT key management and Kafka outbox/consumer reliability notes (protected, unchanged)
- `docs/architecture/Plan RevoCart.md` and `docs/architecture/RevoCart business workflow .pdf` — business workflow reference material (protected, unchanged)

## 8. Known Limitations & Open Decisions

See `docs/traceability/REQUIREMENTS_TRACEABILITY.md` and Section 7 of `docs/architecture/01-architecture-overview-and-service-reconciliation.md` for the complete register. Key items, including conflicts recorded as `OPEN BUSINESS DECISION` (documented only; no source changes):

- Online offer/customer accept-decline workflow has been removed; acquisition pricing is face-to-face only (OD-01 IMPLEMENTED at source).
- Buyer notification inbox/read-unread endpoints have been removed; email/SMS delivery remains `PLANNED` (OD-03).
- Acquisition uploads now accept product photos only (JPEG/PNG/WebP); storage uses a provider abstraction with local filesystem by default and optional MinIO/S3 support (OD-02 partially advanced).
- Purchase payments are simulated (`SIM-...`) and selling payouts are direct admin-recorded; Razorpay/webhooks/refunds/reconciliation and COD are not implemented (`SELECTED`/`PLANNED`).
- Buyer notification inbox aside, email/SMS delivery, templates, delivery logs, retries, and escalation are not implemented (`PLANNED`).
- Many expanded commerce/inventory/acquisition/security/observability requirements are partial or planned — see traceability matrix.
- Reporting failed startup in prior audit evidence (`RestClient.Builder` missing); Phase C added an explicit builder bean, but runtime remains `NOT VERIFIED`. Catalog `/actuator/health` is DOWN due unused Elasticsearch client; neither was re-verified.
- Storage supports local filesystem by default and optional MinIO/S3 through `REVOCART_STORAGE_TYPE=s3`, with separate public and private buckets; production Supabase bucket setup and migration of existing files remain pending (OD-02). Read-only reporting aggregation with degraded sections, placeholder/simplified payment flow, no frontend application in this repository, and shared static internal service token remain known gaps/decisions.
