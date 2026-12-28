# 04 - Developer Guide, Testing & Operations

**Document Status (verified against repository 2026-12-15):** Implemented backend **source baseline** — 9 active business modules (M01, M03–M10) and 2 infrastructure applications. Expanded approved scope is `PARTIALLY IMPLEMENTED` / `PLANNED`; this document describes current setup/operations and flags gaps as `OPEN BUSINESS DECISION`. All work in the working tree is uncommitted; this documentation pass made no commits or pushes.

**Execution status:** Static documentation verification only. No automated tests, Maven builds, Testcontainers, or microservices were run for this pass; execution status is **`NOT VERIFIED`**. Historical prior-audit results are labeled separately and must not be read as fresh evidence. **Prior audit runtime evidence (2026-12-15):** reporting failed startup (`RestClient.Builder` missing; Phase C added an explicit builder bean, runtime still `NOT VERIFIED`), catalog `/actuator/health` 503 DOWN, payments were simulated/direct-recorded at that time (M07 V3/V4 now implement COD, Razorpay verification/webhooks, refunds, audit and idempotency), API error-contract defects. **Fresh payment verification (2026-12-17):** 8 payment-service tests and 8 shared idempotency-filter tests passed; live COD retry flow passed through the gateway.

**Companion documents:** `01` architecture/status; `02` API/security; `03` data/events; `05-service-erds.md`; `06-critical-workflow-sequence-diagrams.md`; `07-data-flow-and-external-integrations.md`; traceability matrix in `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; prior audit in `docs/audit/`.

---

## 1. Repository Layout

```
revocart/
  pom.xml                         # Parent Maven build: 2 infrastructure + 9 business modules (Java 25, Spring Boot 4.1.3)
  mvnw, mvnw.cmd                  # Maven Wrapper
  docker/
    docker-compose.yml            # PostgreSQL 5433, Kafka 9092, Redis 6379, MinIO 9000/9001, ES 9200
    postgres/init-databases.sql   # Creates 9 RevoCart databases (no partner procurement DB)
  .env.example / .env             # Local env template/config (do not commit secrets)
  infrastructure/
    revocart-eureka/              # Port 8761
    revocart-gateway/             # Port 8080
  services/
    revocart-identity-service/            # M01, 8081
    revocart-catalog-search-service/      # M03, 8083
    revocart-inventory-refurb-service/    # M04, 8084
    revocart-pricing-checkout-service/    # M05, 8085
    revocart-order-fulfillment-service/   # M06, 8086
    revocart-payment-service/             # M07, 8087
    revocart-operations-service/          # M08, 8088
    revocart-support-notification-service/# M09, 8089
    revocart-reporting-service/           # M10, 8090
  docs/
    architecture/                 # 01-07 architecture + protected Plan RevoCart.md/pdf
    modules/                      # Per-module baseline + expanded scope alignment (M01, M03-M10)
    development/                  # Protected JWT/Kafka reliability notes (unchanged)
    traceability/                 # REQUIREMENTS_TRACEABILITY.md
    audit/                        # Prior audits + EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md
```

The retired `services/revocart-partner-procurement-service` directory was removed and must not be recreated without approval. No frontend application exists in this repository. No Dockerfiles or CI workflow files exist; only `docker/docker-compose.yml` for local infrastructure.

### 1.1 Per-Service Package Conventions

- Package root `com.revocart.<service>` with subpackages `controller`, `service`, `client` (internal REST clients), `security`, `exception`, `config`, `dto`, and (identity) `entity`/`repository`/`event`; Flyway SQL under `src/main/resources/db/migration`.
- Most services use `JdbcTemplate` directly; identity uses Spring Data JPA entities/repositories. Hibernate `ddl-auto: validate` configured for JPA modules.
- Controllers enforce authorization with `@PreAuthorize` and/or `SecurityConfig` matchers; internal controllers validate `X-Internal-Token` constant-time.
- Error handling uses per-service `ApiException`/`GlobalExceptionHandler` or `ResponseStatusException`; `identity` uses `IdentityException`/`GlobalExceptionHandler`. Contract uniformity is partial (see `02` §1.3 and OD-13).

### 1.2 Security Config Patterns

- Each service is a stateless OAuth2 resource server using JWKS from identity (default `http://localhost:8081/api/v1/auth/.well-known/jwks.json`, override `REVOCART_JWT_PUBLIC_KEY_JWK_URI`) and a `RevocartJwtAuthenticationConverter` mapping `roles`/`permissions` claims to `ROLE_*` and permission authorities. **Identity service** validates tokens against its local public key and additionally applies `AccountStateTokenValidator` (DB lookup: account must be `ACTIVE` and token `tokenVersion` must match) — other services and gateway validate signature/issuer/JWKS only.
- Security configs permit health/docs, public catalog/store/availability GETs where applicable, `OPTIONS`, and `/internal/**` at filter level (token check is in controllers), guard `/api/v1/admin/**` with `ADMIN`, and require authentication otherwise. Method-level `@PreAuthorize` enforces `ADMIN`/`BUYER`/ownership boundaries.
- Gateway WebFlux security validates JWKS lazily, denies `/api/v1/internal/**`, groups buyer/admin routes broadly, and strips/re-injects identity headers (see `02` §4).
- Expanded security requirements (Super Admin flag, permission groups + Redis cache/cross-service enforcement, lockout, password complexity, unified audit) are `PLANNED`/`PARTIALLY IMPLEMENTED`; decisions OD-04..OD-06, OD-13.

---

## 2. Environment & Tooling

- **Java 25** (workstation: `C:\Users\jiten\.jdks\temurin-25`); set `JAVA_HOME`.
- **Docker Desktop with Compose** for local infra and Testcontainers-based identity integration tests.
- **No CI platform configuration exists** (`.github/` absent); branch protection/required checks are not verifiable in the repository (`NOT VERIFIED`).
- **No code-format plugin** (no Google Java Format/Spotless) configured in POM; formatting consistency is manual.
- **No JaCoCo/coverage** configured.

### 2.1 Key Environment Variables

| Variable | Purpose | Default / note |
|---|---|---|
| `JAVA_HOME` | JDK 25 | required by wrapper/build |
| `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Shared Postgres params; DB selected per service | Service YAML defaults `localhost`, `5432`, `revocart`, empty password (`application-local.yml` for identity overrides password default to `revocart_local_change_me`); `.env.example` uses port `5433`, user `postgres`, password `postgres`; set env explicitly |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka | `localhost:9092` |
| `REDIS_HOST`, `REDIS_PORT` | Redis for gateway/identity rate limiting | `localhost`, `6379` |
| `EUREKA_SERVER_URL` | Eureka URL for services/gateway | `http://localhost:8761/eureka/` |
| `REVOCART_JWT_PUBLIC_KEY_JWK_URI` | JWKS URI used by gateway/services | `http://localhost:8081/api/v1/auth/.well-known/jwks.json` |
| `REVOCART_JWT_ISSUER`, `REVOCART_JWT_PRIVATE_KEY_PEM`, `REVOCART_JWT_PUBLIC_KEY_PEM`, `REVOCART_JWT_ACCESS_TTL`, `REVOCART_JWT_REFRESH_TTL`, `REVOCART_JWT_KEY_ID` | Identity JWT signing/validation | default `local` keys generated ephemeral if PEM unset; TTL 15m/7d |
| `REVOCART_INTERNAL_TOKEN` | Shared token for internal controller/client calls | `revocart-local-internal-token` |
| `REVOCART_INVENTORY_URL`, `REVOCART_PAYMENT_URL`, `REVOCART_SUPPORT_URL`, `REVOCART_CATALOG_URL`, `REVOCART_ORDER_URL`, `REVOCART_IDENTITY_URL`, `REVOCART_OPERATIONS_URL` | Internal REST client/reporting base URLs | `http://localhost:808x` (**note operations notification client uses `REVOCART_SUPPORT_URL` as configured**) |
| `REVOCART_RESERVATION_TTL`, `REVOCART_RESERVATION_SCAN_MS` | M04 checkout reservation expiry TTL (ISO-8601) and expiry-job scan interval | `PT15M`, `60000`; the TTL is an operational default pending business approval (OD-08) |
| `REVOCART_UPLOAD_DIR` | Local acquisition attachment storage | `./data/uploads/acquisition` |
| `REVOCART_STORAGE_TYPE` | Storage provider for operations uploads (`local` or `s3`) | `local` |
| `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | S3-compatible storage endpoint and credentials for operations uploads | `http://localhost:9000`, empty credentials |
| `S3_PUBLIC_BUCKET`, `S3_PRIVATE_BUCKET` | Separate buckets for public media and private customer/business files | `revocart-public`, `revocart-private` (when set via `.env`) |
| `S3_REGION`, `S3_PATH_STYLE_ACCESS`, `S3_CREATE_BUCKET_IF_MISSING` | Region, path-style access, and automatic bucket creation | `us-east-1`, `true`, `false` (use `true` for local MinIO, `false` for Supabase) |
| `REVOCART_OTP_TTL`, `REVOCART_OTP_MAX_ATTEMPTS`, `REVOCART_OTP_EXPOSE_CODE` | OTP behavior | 10m, 5; `expose-code` false in base `application.yml`, overridden to `true` by `application-local.yml` (default profile `local`) unless env overrides |
| `REVOCART_RATE_LIMIT_ENABLED/MAX_REQUESTS/WINDOW` | Identity auth rate limit | true, 10, 1m |
| `REVOCART_OUTBOX_*`, `REVOCART_KAFKA_*` | Identity outbox relay and consumer/DLT settings | enabled defaults (see identity YAML) |
| `REVOCART_BOOTSTRAP_ADMIN_EMAIL/PASSWORD/FULL_NAME` | One-time admin bootstrap credentials | none (required for `--bootstrap-admin`) |

Use `.env` or set variables in the shell before starting services. Note `.env` uses `POSTGRES_PORT=5433`; service `application.yml` defaults to `5432` unless env is loaded, and identity's base datasource password is `${POSTGRES_PASSWORD}` (local profile fallback `revocart_local_change_me`) so set env explicitly to match the database. No Config Server exists (`PLANNED`, OD-12); all configuration is local YAML + env overrides.

---

## 3. Build & Test

```powershell
$env:JAVA_HOME = 'C:\Users\jiten\.jdks\temurin-25'
.\mvnw.cmd clean verify
```

Focused module builds/tests, e.g.:

```powershell
.\mvnw.cmd -pl services/revocart-inventory-refurb-service,services/revocart-operations-service -am test
.\mvnw.cmd -pl infrastructure/revocart-gateway -am test
```

### 3.1 Test Strategy Implemented (`PARTIALLY IMPLEMENTED`)

- **Unit/service tests:** domain state-machine tests (`InventoryStatusTest`, `AcquisitionStatusTest`), DTO/service tests, catalog/foundation tests, identity role/permission/outbox/bootstrap/rate-limiter/audit tests.
- **API security/controller tests:** MockMvc web-layer tests with JWT-style security context (`InventoryApiSecurityTest`, `SellingRequestApiSecurityTest`, etc.) verify role boundaries and internal-token checks. Gateway tests (`GatewayApplicationTests`, `GatewayRouteConfigurationTest`, `GatewayRateLimitFilterTest`, `GatewayErrorWebExceptionHandlerTest`, `RevocartJwtAuthenticationConverterTest`) verify route/security/rate-limit behavior; historical test count 16.
- **Reporting tests:** `ReportingServiceTest` verifies aggregation and per-section degradation when downstream unavailable — uses mocked/unit dependencies and did not catch real constructor wiring failure.
- **Integration tests (Testcontainers):** only identity declares `maven-failsafe-plugin`; its 9 Failsafe IT classes (41 tests historical: Flyway/outbox/consumer/auth/bootstrap/lockout/rate-limit) execute during `clean verify` and require Docker. Test sources inventory: 11 modules / 73 test Java files (identity 30 files incl. 9 IT suites; gateway 5 files). The other eight service modules do not activate Failsafe, so their `*ApplicationIT` classes (catalog, inventory, operations, orders, payments, pricing-checkout, reporting, support-notification) are excluded by Surefire (`**/*IT.java`) and are **not executed** by `clean verify`. No JaCoCo/coverage plugin configured.
- **Expanded testing requirements:** broad cross-service API/integration coverage, UI/E2E (no frontend), CI pipeline/required checks, formatting checks, performance/security scans are `PLANNED`/`NOT VERIFIED`; see traceability and OD-13.

### 3.2 Historical Full Verification Result (Prior Audit — Not Re-run)

Run on 2026-12-15 on JDK 25 with Docker available for Testcontainers:

```powershell
$env:JAVA_HOME = 'C:\Users\jiten\.jdks\temurin-25'
.\mvnw.cmd clean verify
```

**Historical result:** `BUILD SUCCESS` — all 11 reactor modules built; **200 tests run, 0 failures, 0 errors, 0 skipped**.

| Module | Tests run (historical) | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `revocart-eureka` | 1 | 0 | 0 | 0 |
| `revocart-gateway` | 16 | 0 | 0 | 0 |
| `revocart-identity-service` | 137 (96 unit + 41 IT) | 0 | 0 | 0 |
| `revocart-catalog-search-service` | 3 | 0 | 0 | 0 |
| `revocart-inventory-refurb-service` | 11 | 0 | 0 | 0 |
| `revocart-pricing-checkout-service` | 3 | 0 | 0 | 0 |
| `revocart-order-fulfillment-service` | 3 | 0 | 0 | 0 |
| `revocart-payment-service` | 3 | 0 | 0 | 0 |
| `revocart-operations-service` | 12 | 0 | 0 | 0 |
| `revocart-support-notification-service` | 3 | 0 | 0 | 0 |
| `revocart-reporting-service` | 8 | 0 | 0 | 0 |

**Fresh payment-service verification (2026-12-17):** `revocart-common` `IdempotencyFilterTest` ran 8 tests and `revocart-payment-service` ran 8 tests (`CodPaymentIntegrationTest` 5, foundation tests 3), all 0 failures/errors; the rebuilt payment service passed health check and the live COD retry flow (first call 502 + FAILED row, retry 201 `PENDING_COD`, replay same id, order CONFIRMED, two rows with the same key). This does not verify live Razorpay calls because local gateway credentials are not configured.

**Limits of that build evidence:** tests passing does not verify runtime wiring — reporting's 8 tests passed while real startup failed (`RestClient.Builder` bean missing; Phase C added an explicit bean, but no startup was run), eight non-identity `*ApplicationIT` classes are not executed, and no full end-to-end gateway smoke is in the automated build. A prior audit runtime smoke through gateway verified 10/11 services start, reporting returns 503/port closed, catalog `/actuator/health` returns 503, and malformed/missing-param/unknown-route requests returned 500. **For this pass, execution status is `NOT VERIFIED`; do not treat the historical build as a gate.**

No commits/pushes are performed as part of development verification.

---

## 4. Local Operations

### 4.1 Start Infrastructure

```powershell
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/docker-compose.yml ps
```

`docker/docker-compose.yml` defines 5 local infrastructure containers: PostgreSQL (`5433`), Kafka (`9092`), Redis (`6379`), MinIO (`9000`/`9001`), Elasticsearch (`9200`) — no service containers/Dockerfiles. Postgres init creates the 9 databases on first volume initialization. If an older volume still contains `revocart_partner_procurement`, it is unused; to reset local volumes run `docker compose -f docker/docker-compose.yml down -v` (destructive).

### 4.2 Local Infrastructure & Startup Flow

```mermaid
flowchart TB
  subgraph Docker["docker/docker-compose.yml (local infra only)"]
    PG[(PostgreSQL :5433<br/>9 RevoCart DBs)]
    KF[(Kafka :9092)]
    RD[(Redis :6379)]
    MN[(MinIO :9000/:9001<br/>configured, unused)]
    ES[(Elasticsearch :9200<br/>unused by catalog logic)]
  end

  subgraph Host["Local host processes (Maven Wrapper / IDE)"]
    EU[Eureka :8761]
    ID[M01 Identity :8081]
    CAT[M03 Catalog :8083]
    INV[M04 Inventory :8084]
    PC[M05 Pricing/Checkout :8085]
    ORD[M06 Orders :8086]
    PAY[M07 Payments :8087]
    OPS[M08 Operations :8088]
    SUP[M09 Support/Notifications :8089]
    RPT[M10 Reporting :8090<br/>prior audit: startup failure<br/>source wiring repaired<br/>runtime NOT VERIFIED]
    GW[Gateway :8080]
  end

  EU -. registry .- ID & CAT & INV & PC & ORD & PAY & OPS & SUP & RPT & GW
  GW -->|lb:// routes via Eureka| ID & CAT & INV & PC & ORD & PAY & OPS & SUP & RPT
  ID --- PG
  CAT --- PG
  INV --- PG
  PC --- PG
  ORD --- PG
  PAY --- PG
  OPS --- PG
  SUP --- PG
  RPT --- PG
  ID -. outbox/Kafka .-> KF
  ID -. auth rate limit .-> RD
  GW -. rate limit .-> RD
  CAT -. unused ES client health probe .-> ES
  OPS -. writes uploads to local disk .-> FS[[REVOCART_UPLOAD_DIR]]

  classDef unused stroke-dasharray: 5 5;
  class MN,ES,KF,RD,FS unused;
```

### 4.3 Service Startup Order

1. `revocart-eureka` (`8761`)
2. `revocart-identity-service` (`8081`) — run `--bootstrap-admin` once first if no admin exists
3. `revocart-catalog-search-service` (`8083`)
4. `revocart-inventory-refurb-service` (`8084`)
5. `revocart-pricing-checkout-service` (`8085`)
6. `revocart-order-fulfillment-service` (`8086`)
7. `revocart-payment-service` (`8087`)
8. `revocart-operations-service` (`8088`)
9. `revocart-support-notification-service` (`8089`)
10. `revocart-reporting-service` (`8090`) — prior audit recorded startup failure (missing `RestClient.Builder` bean); Phase C added an explicit builder bean, runtime `NOT VERIFIED` (see `docs/audit/PRODUCTION_READINESS.md`)
11. `revocart-gateway` (`8080`)

Use `.\mvnw.cmd -pl <module> spring-boot:run "-Dspring-boot.run.profiles=local"` as shown in `README.md`. Verify each service `/actuator/health` and Eureka registration before routing traffic through gateway. Prior audit status: reporting had no listening port; catalog `/actuator/health` is 503 DOWN because unused Elasticsearch client (`compatible-with=9`) conflicts with local Elasticsearch 8.17 while catalog REST/SQL search works via PostgreSQL.

### 4.4 Razorpay Setup (Local)

Razorpay is used by the payment service (`revocart-payment-service`) for online payments and refunds. COD does not use Razorpay.

Set these variables in the root `.env` file (never commit real keys):

```dotenv
RAZORPAY_KEY_ID=
RAZORPAY_KEY_SECRET=
RAZORPAY_WEBHOOK_SECRET=
RAZORPAY_BASE_URL=https://api.razorpay.com/v1
```

- `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET`: Razorpay API keys. Online payment returns `503 PAYMENT_GATEWAY_NOT_CONFIGURED` when either is empty.
- `RAZORPAY_WEBHOOK_SECRET`: secret for the Razorpay webhook. The webhook endpoint checks `X-Razorpay-Signature` with this value. The webhook returns `503 PAYMENT_WEBHOOK_NOT_CONFIGURED` when it is empty.
- `RAZORPAY_BASE_URL`: Razorpay API base URL. Keep the default `https://api.razorpay.com/v1`.

Webhook URL to configure in the Razorpay dashboard:

```text
https://<public-gateway-host>/api/v1/webhooks/payments/razorpay
```

For local Docker runs, `docker/docker-compose.apps.yml` passes the four variables to the payment service only. Recreate the payment container after you change `.env`: `docker compose --env-file .env -f docker/docker-compose.apps.yml up -d --no-deps --force-recreate revocart-payment-service`.

When the keys are empty, COD still works. Online payments and online refunds return `503 PAYMENT_GATEWAY_NOT_CONFIGURED`, and the webhook returns `503 PAYMENT_WEBHOOK_NOT_CONFIGURED`.

### 4.5 Health, Observability & Platform Gaps

| Capability | Status | Evidence / gap |
|---|---|---|
| Actuator health/info/metrics endpoints, health probes | `IMPLEMENTED` | YAML exposure includes `health,info,metrics,prometheus`; health details when authorized; probes enabled. Catalog health DOWN due ES client as above (prior audit). |
| Prometheus scrape endpoint | `CONFIGURED ONLY` / `PARTIALLY IMPLEMENTED` | `prometheus` included in management exposure, but no `micrometer-registry-prometheus` dependency found in POM/Boot starter to validate registry; not verified runtime |
| Grafana/Prometheus stack | `PLANNED` | No compose services/dashboards/alert rules |
| OpenTelemetry/tracing | `PLANNED` | No OTel dependencies/exporters/collector config |
| Structured JSON logging | `PLANNED` | Logging pattern is human-readable with `[corr=%X{correlationId}]`; no JSON encoder configured |
| Correlation IDs | `IMPLEMENTED` | Gateway injects/resolves `X-Correlation-Id`; services use MDC pattern and response header |
| Swagger/OpenAPI | `IMPLEMENTED` | Springdoc per service `/v3/api-docs` + UI; gateway local profile aggregates links to 9 services (no partner service URL); contract accuracy partial |
| Config Server | `PLANNED` | No config-server module/dependency/Compose service/import; config via local YAML + env |
| Container packaging / CI-CD | `PLANNED` | No Dockerfiles, pipelines, GitHub Actions, branch protection config in repo |
| Service-to-service resilience (timeouts/retries/circuit breakers) | `PLANNED` / `OPEN BUSINESS DECISION` | Gateway HTTP client has connect/response timeouts; service internal `RestClient` calls have none configured; synchronous calls inside transactions |

---

## 5. Troubleshooting

| Symptom | Check |
|---|---|
| Service fails DB connection | Correct `POSTGRES_PORT` (local compose maps `5433`), `POSTGRES_USER=postgres`, `POSTGRES_PASSWORD=postgres`, database created by init script; verify `POSTGRES_PASSWORD` matches (identity local profile fallback `revocart_local_change_me`). |
| 401 from gateway | Identity reachable at JWKS URI; token not expired; `local` profile configured; login/OTP completed. |
| 403 on admin route | User must have `ADMIN` role and identity permission authority where required. `BUYER` is forbidden from admin routes including inventory/selling/admin customers/reporting. |
| 403 on internal call | `X-Internal-Token` matches `REVOCART_INTERNAL_TOKEN` on caller and target; gateway must not be used for internal calls. If identity internal stats returns 500, see known defect below. |
| Reporting unavailable (503, port 8090 closed) | **Prior audit defect (2026-12-15):** `ReportingService` constructor required a `RestClient.Builder` bean that was not defined; service failed startup. Phase C added an explicit builder bean (`RestClientConfig`); runtime remains `NOT VERIFIED`. Once running, downstream outage degrades a section (`available=false`) by design. |
| Catalog `/actuator/health` 503 DOWN | **Prior audit defect (2026-12-15):** unused Elasticsearch client sends `compatible-with=9` to local Elasticsearch 8.17; remove/disable ES health indicator or align versions. Catalog REST/search via PostgreSQL still works. |
| Identity internal endpoint returns 500 | **Prior audit defect (2026-12-15):** missing/wrong `X-Internal-Token` on `/internal/v1/identity/stats` returns `500 INTERNAL_ERROR` (no data leaked) instead of 403. |
| Malformed/missing params or unknown route returns 500 | Prior audit defect: validation/missing-param handlers and gateway unimplemented prefixes map to 500 instead of 400/404. See `docs/audit/API_INVENTORY.md`, `TESTING_AND_VERIFICATION.md`. |
| Inventory approval fails | Quality not PASSED, refurbishment not COMPLETED/NOT_REQUIRED, missing/invalid catalog link, device type USED, or device scrapped. |
| Acquisition completion fails at inventory intake | Inventory service down/token mismatch/duplicate sellingRequestId mismatch; completion transaction rolls back and can be retried. Verify `REVOCART_INVENTORY_URL` and `REVOCART_INTERNAL_TOKEN`. |
| Acquisition upload rejected/available formats | Max 10MB per file/25MB request; current service allows `IMAGE`/`DOCUMENT` and JPEG/PNG/WebP/PDF (conflicts with approved product-photos-only scope OD-02); verify `REVOCART_UPLOAD_DIR` writable. |
| Local OTP not visible | Confirm `local` profile and `REVOCART_OTP_EXPOSE_CODE=true`; response `devCode` is development-only; no real email/SMS is sent. |
| Redis unavailable | Gateway/identity rate limiters fall back to local in-process counters; behavior degrades per instance and logs warning. |
| Partner procurement references | Should only appear in historical identity migrations V1/V3/V5 and tests verifying absence/migration; no active module/route/build/docker/config reference should exist. |
| Online payment fails with gateway error | Online methods need `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET`; webhooks need `RAZORPAY_WEBHOOK_SECRET`. Missing config returns `PAYMENT_GATEWAY_NOT_CONFIGURED` or `PAYMENT_WEBHOOK_NOT_CONFIGURED` (503). COD does not need gateway keys. Selling payouts are still admin-recorded (`RC-SPAY-...`), not real transfers. |

---

## 6. Deviations, Conflicts & Open Operations Decisions

All items are `OPEN BUSINESS DECISION` / `PLANNED` and were not resolved by source changes in this documentation pass:

| ID | Area | Decision / gap |
|---|---|---|
| OD-04 | Super Admin privilege | Define flag/grant rules/bootstrap semantics. |
| OD-06 | Password/lockout | Define complexity, lockout/unlock, and operational support. |
| OD-12 | Config Server / secrets / Kafka / ES / reporting | Choose config backend and secret rotation; Kafka domain rollout; ES disposition; reporting architecture/resilience (startup wiring repaired at source level). |
| OD-13 | API/testing/CI/observability | Define error contract/validation/idempotency; Failsafe/Testcontainers rollout across services; GitHub Actions/branch protection/format; Prometheus/Grafana/OTel/JSON logging stack; packaging/CI-CD topology. |
| D-04 | Reporting startup defect (missing `RestClient.Builder`) | Phase C added an explicit builder bean; runtime `NOT VERIFIED`; architecture/resilience remain OD-12/OD-13. |
| D-01 / OD-02 | Upload storage/scanning/retention | Product photos only + private S3; malware scanning; lifecycle policy. |
| Production secrets/auth | JWT signing key storage/rotation, DB credentials, internal token rotation | See protected `docs/development/JWT-KEY-MANAGEMENT.md` and OD-05/OD-12; no secrets management configured in repo. |
