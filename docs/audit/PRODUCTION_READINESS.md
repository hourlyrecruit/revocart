# RevoCart Production Readiness Audit

**Audit date:** 2026-12-15
**Method:** Inspection of Docker/Compose assets, service configuration, profiles, environment template, dependency/config usage, source/runtime evidence, automated build and isolated live smoke verification. No deployment, infrastructure, security, or configuration changes were made.

> **Secret handling:** This audit does not reproduce credentials, tokens, private keys, or passwords. Findings refer to configuration keys, default/placeholder locations, and code behavior only.

---

## 1. Verdict

**Status: NOT PRODUCTION READY — local development baseline only.**

The backend builds cleanly (200/200 automated tests) and most business APIs work in a local single-node setup, but it cannot be deployed to a shared/production environment as-is:

- **Runtime blockers:** Reporting service fails startup (`RestClient.Builder` missing) and catalog actuator health is DOWN (503) because of an unused Elasticsearch client/server mismatch.
- **Security blockers:** shared static default internal token on directly reachable service ports; inconsistent logout/access-token revocation across services; simulated payments/direct payout recording with no gateway, webhooks, signatures, refunds, or reconciliation; JWT key fallback to ephemeral keys and placeholder local secrets; internal `RestClient`s without timeouts/retries/circuit breakers, often inside DB transactions.
- **API contract blockers:** malformed/missing request parameters, identity internal token failures, and gateway-routed unimplemented paths return 500 instead of proper 4xx.
- **Platform gaps:** no application Dockerfiles, no production/staging profiles, no CI/CD pipeline, no ECS/Kubernetes/Terraform or ECR assets, no secrets manager/KMS integration, no TLS/reverse-proxy config, no observability backend/tracing/alerting, no backups/DR/runbooks, no per-service database users.
- **Unimplemented external integrations:** real payment gateway/refunds/reconciliation, real payout/bank/UPI transfer, SMS/email/push delivery, Elasticsearch search indexing, MinIO/S3 storage, carrier/shipping integration.

---

## 2. Readiness Scorecard

| Dimension | Readiness | Evidence |
|---|---|---|
| Build & unit tests | **PASS (baseline)** | `.\mvnw.cmd clean verify` → BUILD SUCCESS, 11/11 modules, 200 tests, 0 fail/error/skip; uneven coverage, no JaCoCo, 8 dormant `*IT` classes |
| Runtime startup | **FAIL** | 10/11 apps start in smoke; reporting fails startup; catalog `/actuator/health` 503 DOWN |
| API contracts & error semantics | **FAIL** | Several 500s for client/route errors; routed but unimplemented endpoints; inconsistent validation coverage |
| Functional business flows | **PARTIAL** | Buying/acquisition/support flows verified live with simulated payment; reporting unusable; refunds/returns not implemented |
| Authentication/authorization | **PARTIAL / FAIL for shared env** | JWT/BCrypt/refresh rotation/reuse detection/role guards/ownership checks pass; logout/suspension token revocation gap across services; default internal token |
| Payment/financial readiness | **FAIL** | Simulated purchase payments, manually recorded payouts, no webhooks/signatures/refunds/reconciliation; paid cancellation inconsistency |
| Data architecture | **PARTIAL** | Real per-service DB isolation, 25 Flyway migrations, local constraints/indexes; no cross-service FKs; dual-write/transaction risks; PII/IMEI plaintext; no backups/DR |
| Secrets & key management | **FAIL** | Local placeholders committed in template/config defaults; ephemeral JWT key fallback; no secrets manager; local OTP `devCode` exposure in local profile |
| Network & edge security | **FAIL** | HTTP-only localhost services; direct service ports exposed; permissive localhost CORS wildcard with credentials at gateway; public Swagger/OpenAPI; XFF trust for rate limiting |
| Resilience / failure handling | **FAIL** | No internal call timeouts/retries/circuit breakers; remote calls inside `@Transactional`; notification failures swallowed; no distributed transaction/outbox except identity Kafka outbox |
| Observability | **PARTIAL** | Actuator health/info/metrics/prometheus configured and partly protected; no metrics backend/tracing/log aggregation/dashboards/alerts |
| Infrastructure/deployment | **FAIL** | Only local 5-container Compose file; no app containers/images/Dockerfiles/manifests/CI-CD/TLS/backups |
| External integrations | **MOSTLY NOT IMPLEMENTED / BLOCKED** | Payments/payouts, notifications delivery, object storage, search indexing, carrier absent; Kafka identity-only, not business messaging |

---

## 3. Infrastructure & Deployment Inventory

### 3.1 Local infrastructure (`docker/docker-compose.yml`)

Compose project `revocart-local-infra`, bridge network `revocart-net`, 5 named local volumes, 5 containers:

| Container | Image | Ports | Notes |
|---|---|---|---|
| `revocart-postgres` | `postgres:17-alpine` | 5433→5432 | Local credentials via env/defaults; mounts `docker/postgres/init-databases.sql`; healthcheck; named volume |
| `revocart-kafka` | `apache/kafka:3.9.0` | 9092 | Single KRaft broker (broker+controller), **PLAINTEXT**, replication factor 1; healthcheck; named volume; no topic provisioning, SASL/TLS, or ACLs |
| `revocart-redis` | `redis:7.4-alpine` | 6379 | AOF enabled; healthcheck; named volume; no auth/TLS |
| `revocart-minio` | `alpine/minio:RELEASE.2025-10-15T17-29-55Z` | 9000, 9001 | Local root credentials via env/defaults; console on 9001; healthcheck; named volume; **not used by business code** |
| `revocart-elasticsearch` | `elastic.co/elasticsearch:8.17.0` | 9200 | Single node, `xpack.security.enabled: "false"`, 512 MB heap; healthcheck; named volume; catalog client sends `compatible-with=9` header → health failure; **not used for business search** |

`docker/postgres/init-databases.sql` creates exactly 9 service databases: `revocart_identity`, `revocart_catalog_search`, `revocart_inventory_refurb`, `revocart_pricing_checkout`, `revocart_order_fulfillment`, `revocart_payments`, `revocart_operations`, `revocart_support_notification`, `revocart_reporting`. (A legacy local `revocart_partner_procurement` database exists in the developer instance outside the init script; active code does not use it.)

### 3.2 Application runtime layout

| Application | Port | Database | Notes |
|---|---:|---|---|
| `revocart-eureka` | 8761 | — | Eureka server; actuator exposes health/info only |
| `revocart-gateway` | 8080 | — | WebFlux gateway; routes via `lb://` Eureka discovery; actuator health/info/metrics/prometheus |
| `revocart-identity-service` | 8081 | `revocart_identity` | JWT issuer/JWKS, OTP, roles/permissions, outbox/Kafka; defaults profile to `local` |
| `revocart-catalog-search-service` | 8083 | `revocart_catalog_search` | PostgreSQL catalog/search; unused ES starter causes health check failure |
| `revocart-inventory-refurb-service` | 8084 | `revocart_inventory_refurb` | JDBC + Flyway |
| `revocart-pricing-checkout-service` | 8085 | `revocart_pricing_checkout` | JDBC + Flyway; internal calls to catalog/orders |
| `revocart-order-fulfillment-service` | 8086 | `revocart_order_fulfillment` | JDBC + Flyway; internal calls to catalog/notifications |
| `revocart-payment-service` | 8087 | `revocart_payments` | JDBC + Flyway; simulated purchase payment / direct payout recording |
| `revocart-operations-service` | 8088 | `revocart_operations` | JDBC + Flyway; acquisition lifecycle; local filesystem uploads |
| `revocart-support-notification-service` | 8089 | `revocart_support_notification` | JDBC + Flyway; in-app tickets/notifications |
| `revocart-reporting-service` | 8090 | `revocart_reporting` | Read-only HTTP aggregation; **fails startup** (no `RestClient.Builder` bean) |

All applications are standard Spring Boot executable JARs. Startup instructions in README use `spring-boot:run`/JAR execution with `local` profile and local env configuration.

### 3.3 Profiles

- Every service/infrastructure app ships `application.yml` + `application-local.yml`.
- All documented startup commands and the smoke test explicitly activate the `local` profile; identity additionally sets `spring.profiles.default: local` in base `application.yml`.
- **No** `application-prod.yml`, `application-staging.yml`, `application-test.yml` (tests use Testcontainers/profile overrides), or environment-specific allowlists/secrets configuration exists in the repository.

### 3.4 Deployment / CI-CD assets

Search across the repository (excluding `target`/`.git`) found:

- `docker/docker-compose.yml` — the **only** deployment/infrastructure artifact.
- **No** application `Dockerfile`, `.dockerignore`, container build scripts, image registry/repository definitions, or ECR assets.
- **No** CI/CD configuration (`.github`, GitLab CI, Jenkins, Azure Pipelines, CircleCI, etc.).
- **No** Kubernetes/Helm/ECS/Compose application manifests or Terraform/IaC.
- **No** reverse proxy/ingress/TLS termination, service mesh, autoscaling, blue/green or canary configuration.
- **No** production runbooks, backup/restore scripts, monitoring dashboards, or alert rules.

---

## 4. Configuration, Secrets & Key Management

### 4.1 Environment template (`.env.example`)

The template documents _names only_ (values are local placeholders/empty and not reproduced here):

- PostgreSQL: `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB`.
- Kafka: `KAFKA_BOOTSTRAP_SERVERS`.
- Redis: `REDIS_HOST`, `REDIS_PORT`.
- Elasticsearch: `ELASTICSEARCH_URIS`.
- MinIO: `MINIO_ENDPOINT`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET`.
- Discovery: `EUREKA_SERVER_URL`.
- JWT/security: `REVOCART_JWT_ISSUER`, `REVOCART_JWT_PUBLIC_KEY_JWK_URI`, `REVOCART_JWT_PRIVATE_KEY_PEM`, `REVOCART_JWT_PUBLIC_KEY_PEM`, `REVOCART_JWT_KEY_ID`, `REVOCART_JWT_ACCESS_TTL`, `REVOCART_JWT_REFRESH_TTL`.
- Bootstrap admin (operator command only, empty by default): `REVOCART_BOOTSTRAP_ADMIN_EMAIL`, `REVOCART_BOOTSTRAP_ADMIN_PASSWORD`, `REVOCART_BOOTSTRAP_ADMIN_FULL_NAME`.
- Internal service auth: `REVOCART_INTERNAL_TOKEN` (local default exists in code/config/template).
- Uploads: `REVOCART_UPLOAD_DIR` (local filesystem; MinIO SDK not present).
- Local dev OTP: `REVOCART_OTP_EXPOSE_CODE`.

### 4.2 Key findings

1. **JWT key fallback:** `JwtTokenProvider` reads RS256 private/public PEM from env. If blank, it generates an ephemeral 2048-bit RSA key and logs a warning that access tokens stop working after restart. There is no fail-fast for non-local profiles; local identity profile also enables OTP `devCode` exposure unless overridden. `.env.example` leaves PEM variables empty and provides local-only instructions.
2. **Default local values in configs:** each `application-local.yml` carries a local placeholder DB password default; base configs carry local default internal token, localhost DB/Redis/Kafka/Elasticsearch/MinIO URLs, and localhost JWKS URI. This is plausible for local development but not a production secrets strategy.
3. **Shared static internal token:** all services use the same `X-Internal-Token` default; no per-service identity, scopes, rotation, mTLS, or secrets-manager injection.
4. **Admin bootstrap:** operator-only CLI (`--bootstrap-admin`), env-provided credentials, exits after run; no seeded admin account. This is a good control, but requires operational runbook/secret handling.
5. **Unused config surfaces:** MinIO properties appear in multiple services with no MinIO SDK/client; Elasticsearch URI in catalog is only probed by actuator health; Kafka config exists in all business services though only identity uses Kafka.

---

## 5. Runtime & API Blockers (Verified Live)

### B-01 — Reporting service fails to start (release blocker)
- `ReportingService` constructor parameter injects `org.springframework.web.client.RestClient$Builder`; no such bean is configured in the reporting application context.
- Startup log: `UnsatisfiedDependencyException` → `No qualifying bean of type 'org.springframework.web.client.RestClient$Builder' available`; context closes; port 8090 closed.
- Gateway `/api/v1/admin/analytics/overview` → **503**; all 10 reporting endpoints unavailable.
- 8 reporting tests still pass (mocked/narrow tests; real startup IT not executed).
- **Required:** provide a `RestClient.Builder` bean or construct `RestClient.builder()` clients, add a real context-startup test, verify analytics through gateway.

### B-02 — Catalog actuator health DOWN (503)
- Catalog REST works (PostgreSQL `LIKE` search), but `/actuator/health` reports DOWN because auto-configured Elasticsearch health indicator (client sends `Accept: application/vnd.elasticsearch+json; compatible-with=9`) is rejected by local Elasticsearch 8.17 (`Accept version must be either version 8 or 7, but found 9`).
- **Required:** remove/disable unused Elasticsearch dependency/health indicator, or align client/server versions before enabling indexing; add health assertion to startup verification.

### B-03 — Error-status contract inconsistencies
- Catalog `page=abc` → 500; inventory missing `productIds` → 500; identity `/internal/v1/identity/stats` missing/wrong token → 500; gateway-routed unimplemented paths → downstream 500 instead of 404.
- Global exception handlers lack mappings for type mismatch/missing parameter/no-handler/response-status cases; frontend and monitoring need stable 400/403/404/405/409/415 semantics.

### B-04 — Gateway routes without controllers
- Routed prefixes with no service handlers: catalog `/api/v1/search/**` and `/api/v1/admin/search/**`; pricing `/api/v1/pricing/**` product routes, `/api/v1/admin/pricing/**`, `/api/v1/admin/promotions/**`; operations `/api/v1/repairs/**`, `/api/v1/admin/workforce/**`; webhook routes for payments/orders/support. They return 500 today.
- Remove/gate unimplemented routes or implement explicit 404/placeholder contracts; keep gateway route/security tests aligned with actual controllers.

### B-05 — Session/logout behavior and financial-state defects
- Logout revokes refresh tokens but existing access tokens remain valid until 15-minute expiry; account-state validation exists only in identity's JWT decoder, not other services.
- Paid order cancellation restores stock and cancels order, but purchase payment remains `SUCCESS` with no refund.
- Decide/document frontend-visible semantics and fix state consistency before building UX around them.

---

## 6. Security & Compliance Readiness (Summary)

Full detail and evidence are in `SECURITY_AUDIT.md`.

| Severity | Finding | Production impact |
|---|---|---|
| HIGH | Shared static default internal token; direct service port reachability bypassing gateway (H-01) | Unauthorized internal reads/stock/payment/order mutations if any environment reachable with default token |
| HIGH | Logout/account suspension does not promptly invalidate access tokens outside identity (H-02) | Stolen tokens remain usable up to 15 minutes; inconsistent revocation |
| HIGH | Simulated/direct payments, no PSP verification/refunds/reconciliation; paid-cancel inconsistency (H-03) | Financial loss/accounting integrity failure; cannot accept real money |
| HIGH | JWT ephemeral-key fallback, placeholder/local secrets, no production profile/secrets manager (H-04) | Auth outage on restart/scale; secret leakage risk |
| HIGH | Internal REST calls lack timeouts/retries/circuit breakers and run inside DB transactions (H-05) | Cascading outages, connection/lock exhaustion |
| MEDIUM | 500s for client/route errors; XFF rate-limit spoofing; permissive localhost CORS with credentials; public Swagger/actuator; upload MIME-only/local storage/no AV; unauthenticated webhook matchers without handlers; limited Bean Validation coverage; plaintext PII/IMEI; no account lockout beyond rate limit | Multiple exploitable/abuse paths; compliance exposure |
| LOW | Single shared Postgres user; local-only profiles; stale local identity DB at V6 / legacy partner DB present | Weak isolation/operational hygiene |

**Verified controls that pass:** only `ADMIN`/`BUYER` roles enforced by check constraint/seed/guards; gateway strips identity/internal headers and injects JWT-derived identity; gateway denies internal paths; buyer/admin and ownership checks worked in smoke; BCrypt password/OTP hashing; SHA-256 opaque refresh token hashing with rotation/reuse detection; JWT RS256 with JWKS; constant-time internal-token comparison; admin bootstrap CLI-only; SQL queries parameterized (no injection found); CSRF disabled for stateless bearer API with Cookie stripped at gateway; no sensitive values logged; actuator metrics/prometheus protected by auth in observed probes.

---

## 7. Integration Readiness Matrix

| Integration / Capability | Current state | Readiness | Notes |
|---|---|---|---|
| PostgreSQL + Flyway | 9 isolated DBs, 25 migrations, local container | **READY (local)** / **NOT READY (prod)** | No managed DB/secrets/per-service roles/backups/DR; single shared user |
| Redis | Local container; gateway + identity rate limiters with in-memory fallback | **PARTIAL** | No auth/TLS/cluster; fallback makes limits per-instance; no alerting |
| Kafka | Local single-node plaintext broker; identity outbox producer + consumer infrastructure | **PARTIAL / CONFIG-ONLY** | Not used for business communication; other services config-only; no topic provisioning/ACLs/TLS/SASL/monitoring/DLT ops; no producer for workforce topic |
| Elasticsearch | Local container; catalog dependency/config only; search uses PostgreSQL `LIKE` | **NOT READY** | Unused; health indicator breaks catalog health; no indexing/projection/reindex tooling |
| MinIO / object storage | Local container + unused properties; uploads stored on local filesystem in operations | **NOT IMPLEMENTED for business use** | No SDK/signed URLs/AV; local disk not suitable for multi-instance production |
| Payment gateway (purchase) | No PSP dependency/config/credentials/calls; `SIM-…` reference | **NOT IMPLEMENTED / SIMULATED** | Requires real adapter, webhooks/signature verification, idempotency, refunds, reconciliation, PCI scope decisions |
| Payout provider (selling) | Admin manually records outcome/reference via operations→payments | **NOT IMPLEMENTED / DIRECT RECORDING** | Requires payout provider or controlled manual process with approvals/audit |
| Refunds / returns / chargebacks | None | **NOT IMPLEMENTED** | Paid cancel leaves payment `SUCCESS`; no refund states/API/tables |
| SMS/email OTP & notification delivery | OTP stored hashed with devCode exposure in local; notifications in-app only | **NOT IMPLEMENTED** | No provider integration; external delivery blocked; production must disable devCode |
| Support/notifications | In-app tickets/messages/notification read state | **READY (local baseline)** | No external delivery/outbox; basic automated coverage only |
| Eureka service discovery | Local Eureka; gateway `lb://`; internal RestClients use static URLs | **PARTIAL** | Internal calls bypass discovery/load balancing; no resilience config |
| Gateway | Routing, JWT, header hygiene, rate limits, CORS, 3s/15s HTTP timeouts | **PARTIAL** | Route gaps; no retry/circuit breaker; permissive CORS; local-only config |
| Reporting | Code/tests present; service cannot start | **BLOCKED (runtime)** | Fix bean wiring and verify all sections; downstream degradation logic exists |
| Carrier / shipping / fulfillment provider | None; admin status transitions only | **NOT IMPLEMENTED** | External shipping integration absent |
| Supplier procurement | Offline external process; admin supplier stock entry endpoint | **IMPLEMENTED (offline)** | Supplier/partner portal intentionally absent by finalized model |

---

## 8. Missing Production Capabilities Checklist

| Capability | Present? | Required action |
|---|---|---|
| Application Dockerfiles / reproducible images | No | Add multi-stage builds, non-root users, healthchecks, SBOM/image scanning |
| CI/CD pipeline (build/test/scan/push/deploy) | No | Add pipeline running `mvnw clean verify`, integration tests, image scan, ECR push, staged deploy, migration gate |
| Production/staging profiles & env validation | No | Add strict profiles, fail-fast on missing secrets/keys, disable dev OTP exposure/Swagger; validate CORS/JWKS/internal token |
| Secrets manager/KMS + key rotation | No | Externalize DB/Redis/internal/JWT/PEM/payment secrets; remove committed defaults; rotation runbook |
| TLS / reverse proxy / security headers | No | Terminate TLS at ingress; HSTS/nosniff/frame/CSP policies; restrict direct service ports |
| Service-to-service auth & network isolation | Shared static token | mTLS or scoped short-lived service tokens; private network policies; remove defaults |
| Internal resilience | None on RestClients | Connect/read timeouts, idempotent retries, circuit breakers/bulkheads; move calls out of transactions/outbox |
| Observability (metrics/tracing/logs/alerts) | Actuator only | Add metrics registry/backend, tracing, centralized logs, dashboards/alerts, SLOs, synthetic checks |
| Health/readiness/liveness & graceful shutdown | Actuator health (catalog broken) | Fix health; configure probes, separate management port/access, startup verification in CI/CD |
| Backups / restore / DR | No | Automated encrypted backups, restore drills, RPO/RTO, retention |
| Per-service DB least privilege | Single local user | Separate DB roles/users, restricted network, audit, rotation |
| PII/IMEI data protection & retention | Plaintext | Column encryption/tokenization/masking, retention/deletion, access audit, secure backups |
| Upload/content security | MIME-only local disk | Magic-byte validation, AV scanning, private object storage, quotas/retention, safe headers |
| Payment/refund/reconciliation/payout controls | None (simulated/manual) | Real PSP integration, signed webhooks, idempotency, refund/cancel saga, settlement reconciliation, payout integration/dual control |
| Notification delivery | In-app only | Provider adapters + durable outbox/retry for email/SMS/push |
| Search indexing (if required) | Not implemented | Either keep SQL search and remove ES or implement indexing/sync/reindex |
| API contract/OpenAPI governance | Partial/public | Versioning/compat checks, contract tests, restrict docs in prod |
| Automated tests quality | Uneven | Run dormant ITs, add cross-service/workflow/negative tests, JaCoCo gates |
| Load/performance/chaos/security testing | No evidence | Execute before launch; pen test, dependency/secret scan, load test |
| Runbooks/on-call/incident response | No | Operational documentation, escalation, recovery procedures |

---

## 9. Prioritized Path to Readiness (Not Applied)

### Before frontend development
1. Fix reporting service startup (`RestClient.Builder` bean or direct builder clients) and prove all reporting endpoints through gateway.
2. Fix/disable catalog Elasticsearch health check; require `/actuator/health` UP for every service.
3. Normalize 4xx error contracts (400 type/missing parameter/validation; 403 internal token including identity; 404 unknown/unimplemented routes; 409 conflicts) and add tests.
4. Remove or explicitly gate gateway routes with no controller; align route/security config with real API surface.
5. Resolve and document payment/cancel/refund semantics and logout/access-token revocation expectations; mark simulated payments clearly in frontend contract.
6. Provide frontend dev runbook: stable JWT PEM keys (not ephemeral), bootstrap admin procedure, local profile settings, CORS origin confirmation, known BLOCKED features (real payments/payouts, reporting until fixed, external notifications, ES search, object storage, carrier).

### Before production
1. Replace simulated payments and direct payout recording with real PSP/payout integrations (or formally restrict product scope); implement signed webhooks, idempotency, refunds/cancellation orchestration, reconciliation/settlement.
2. Remove shared default internal token; use secrets manager + per-service auth/mTLS/scoped tokens; restrict service ports/network; fail startup when required secrets/JWT keys are absent.
3. Fix access-token revocation policy across services/gateway (token version/status validation, short TTL or central introspection) and consistency on logout/suspension.
4. Add timeouts/retries/circuit breakers to all internal clients; move remote calls out of DB transactions or adopt outbox/saga; add outbox for durable notifications/side effects.
5. Add production profiles, secrets injection, TLS/reverse proxy/security headers, CORS allowlists, disabled Swagger/dev OTP, separate/protected actuator.
6. Fix rate-limit trust boundary (trusted proxy/XFF handling, service-level limits, login lockout/credential-stuffing protections).
7. Harden uploads (magic bytes/AV/object storage/safe download headers), encrypt/mask PII/IMEI, add retention/deletion, least-privilege per-service DB roles and backups/DR.
8. Add application Dockerfiles, CI/CD (tests, scans, image build/push, migration gate, deployment), observability stack (metrics/tracing/logs/alerts), and operational runbooks.
9. Implement durable external notification delivery (email/SMS/push) and decide Elasticsearch/MinIO usage (implement or remove unused dependencies/configs).
10. Expand automated tests (core workflows, failure modes, error contracts, internal token, ownership, payment/refund, uploads, startup/context/health) and run load/pen/dependency/secret scans.

### Ongoing technical improvements
- Add JaCoCo coverage gates; activate Failsafe and dormant `*IT` classes across modules; add cross-service contract tests.
- Standardize DTO validation (`@Valid` + Bean Validation) and pagination/error/response models across all services.
- Document API versioning and OpenAPI per service/gateway; add route/contract consistency checks.
- Add outbox-based event choreography/reporting read models if Kafka is intended beyond identity; otherwise remove unused Kafka stubs/config from other services.
- Clean up local environment hygiene: migrate pre-existing local identity DB past V6, remove legacy `revocart_partner_procurement` DB after owner approval, document current migration history.

---

## 10. Conclusion

RevoCart is an **implemented local-development backend baseline** with good domain decomposition, real database isolation, working core buying/acquisition/support flows, and a green Maven build. It is **not production ready**: reporting does not start, catalog health is DOWN, API error semantics are inconsistent, security/secret/resilience controls are local-only, payment functionality is simulated/direct-recorded, and the deployment/observability/backup/compliance layers are absent. The blockers in §5 must be cleared before frontend integration can rely on stable contracts; the security and platform work in §6–§8 is required before any production or real-money use.
