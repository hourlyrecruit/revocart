# 04 — Developer Guide, Testing & Operations

**Document Status:** Planned Baseline — Pending Architectural Review & Approval  
**Project Phase:** Planning → Technical Documentation → Architecture Review → Approval → Implementation  
**Source Specification:** `RevoCart_Backend_Architecture_Technical_Specification.md`

---

## 1. Repository & Package Standards

### 1.1 Repository Strategy (`OPEN DECISION`)

> [!IMPORTANT]
> **OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE:** Choose repository layout before creating Maven projects:
> - **Option A:** One Git repository per independently deployable module/service (plus `revocart-eureka` and `revocart-gateway`).
> - **Option B:** Structured multi-module Maven/Git monorepo with strict per-service CI path filters and independent Docker builds.

Regardless of repo layout, **every deployable service directory/repo must include**:
- Maven Wrapper (`mvnw`, `mvnw.cmd`) and `pom.xml`
- Spring Boot source code & unit/integration tests
- Service-owned Flyway migrations (`src/main/resources/db/migration`)
- OpenAPI specification / `springdoc-openapi` configuration
- `Dockerfile` (multi-stage container build)
- Actuator health/readiness configuration & JSON logging config
- `application.yml` and `application-local.yml` templates (zero committed secrets)
- `README.md` (local run, test, env vars) and service ADRs

### 1.2 Standard Java Package Structure

Every business module follows clean layered/hexagonal separation (Section 12.2 of the architecture spec):

```text
src/main/java/com/revocart/<module>/
├── <Module>Application.java
├── config/                  # Spring configuration, Jackson, OpenAPI, Kafka, Redis
├── security/                # Spring Security filter chain, JWT/principal mapping, ownership guards
├── controller/
│   ├── request/             # Validated inbound Request DTOs (Java records/classes)
│   └── response/            # Outbound Response DTOs
├── application/
│   ├── service/             # Transactional orchestration & application services
│   └── usecase/             # Fine-grained command/query handlers (optional per complexity)
├── domain/
│   ├── model/               # Aggregate roots, entities, value objects, state enums
│   ├── event/               # Domain event definitions
│   ├── exception/           # Domain-specific exceptions mapped to error codes
│   └── repository/          # Domain repository interfaces
├── infrastructure/
│   ├── persistence/         # JPA entities (if separated), Spring Data JPA repos, Outbox repo
│   ├── messaging/           # Kafka producers, outbox relay, idempotent consumers
│   ├── client/              # Synchronous REST clients to peer modules / external providers
│   └── storage/             # Amazon S3 adapter (where applicable)
└── common/                  # Module-local helpers only
```

**Strict Coding Guardrails for Developers & AI Agents:**
- Constructor injection only (no field `@Autowired`).
- Thin controllers: zero business logic or repository calls in `@RestController`.
- Explicit `@Transactional` boundaries in `application/service` (read-only `@Transactional(readOnly = true)` for queries).
- Never return JPA `@Entity` objects from controllers or publish them directly to Kafka.
- Keep shared libraries minimal and purely technical (error contract, correlation ID filter, event envelope).

---

## 2. Local Development Setup (`revocart-eureka` & `revocart-gateway`)

### 2.1 Local Infrastructure Components

| Component | Purpose | Local Default Port |
|---|---|---:|
| `revocart-eureka` | Separate Spring Boot Eureka Server (`@EnableEurekaServer`) | `8761` |
| `revocart-gateway` | Spring Cloud Gateway + LoadBalancer + Eureka Client | `8080` |
| Business Modules (M01–M10) | Register with Eureka under `local` profile | Unique port per module (e.g., `8081`–`8090` `PROPOSED — REQUIRES APPROVAL`) |
| Local Dependencies | PostgreSQL, Kafka, Redis, MinIO (S3 compat), Elasticsearch | Standard Docker Compose ports |

### 2.2 Reference Local Configuration Examples (Documentation Only)

**`revocart-eureka/src/main/resources/application-local.yml`**
```yaml
server:
  port: 8761

spring:
  application:
    name: revocart-eureka

eureka:
  client:
    register-with-eureka: false
    fetch-registry: false
  server:
    enable-self-preservation: true
```

**Registering Business Module `application-local.yml`**
```yaml
server:
  port: 8083

spring:
  application:
    name: revocart-catalog-service

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
    register-with-eureka: true
    fetch-registry: true
  instance:
    prefer-ip-address: true
```

**`revocart-gateway/src/main/resources/application-local.yml`**
```yaml
server:
  port: 8080

spring:
  application:
    name: revocart-gateway
  cloud:
    gateway:
      routes:
        - id: catalog-service
          uri: lb://revocart-catalog-service
          predicates:
            - Path=/api/v1/products/**,/api/v1/categories/**,/api/v1/brands/**,/api/v1/search/**

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
    register-with-eureka: true
    fetch-registry: true
```

### 2.3 Local Development Rules

1. Keep all Eureka settings strictly inside `application-local.yml` (activated via `--spring.profiles.active=local`). Never leak Eureka config into `application.yml` or AWS profiles.
2. When running inside Docker Compose, override `defaultZone` to `http://revocart-eureka:8761/eureka/` instead of `localhost`.
3. **Startup sequence:** Infrastructure (PostgreSQL, Kafka, Redis, MinIO) → `revocart-eureka` (verify `http://localhost:8761`) → Business Modules → `revocart-gateway`.
4. Always test end-to-end API flows via `http://localhost:8080`, never bypassing the gateway for client integration tests.
5. Never embed `spring-cloud-starter-netflix-eureka-server` inside the Gateway or any business module.

---

## 3. Testing Strategy & Quality Gates

### 3.1 Approved Test Stack

| Layer | Tooling | Scope & Rule |
|---|---|---|
| **Unit Tests** | JUnit 5 + Mockito | Pure domain rules, state transitions, pricing/coupon math, validation logic. |
| **Persistence & Integration** | Spring Boot Test + **Testcontainers** (PostgreSQL, Kafka) | Real Flyway migrations, JPA queries, transactional outbox, optimistic locking, idempotent Kafka consumers. |
| **API & Security Tests** | MockMvc / WebTestClient + Postman collections | Request validation (`400`), auth (`401`), role/ownership isolation (`403`), idempotency (`409`), error schema compliance. |
| **Contract Tests** | OpenAPI schema checks & consumer-driven event/API contracts | Prevent breaking changes across module boundaries. |
| **Performance & Load** | k6 | Search, catalog browse, inventory reservation concurrency, checkout spikes. |
| **Security Scanning** | OWASP ZAP + dependency/container image scanners | Dynamic security testing on staging; zero critical CVEs in ECR images. |

### 3.2 Mandatory Business Test Scenarios

Every phase release must pass automated tests for:
- Partner onboarding, approval, suspension, and supply submission isolation.
- New product receiving & authenticity verification vs. `USED` intake & refurbished quality approval gate.
- Prevention of `USED` devices appearing as sellable catalog items.
- Concurrent inventory reservation preventing double-sale of unique serial/IMEI units.
- Pricing/coupon calculation and duplicate redemption protection.
- Checkout idempotency, Razorpay webhook signature verification, duplicate webhook handling, timeout reconciliation, and refunds.
- Order cancellation, return, exchange, and shipment delivery updates.
- Repair booking, technician assignment, customer estimate approval/rejection, and repair closure.
- Workforce permission scoping (least privilege) and KYC document access isolation.

### 3.3 Test Environment Rules

- Isolated database per service; deterministic test data; automatic cleanup.
- **Never** use production Razorpay, KYC, SMS, or SES credentials in automated tests; use sandboxes and wiremock/test fixtures.

---

## 4. CI/CD Pipeline Baseline (GitHub Actions → AWS ECR / ECS)

### 4.1 CI Stages (Per Service / Module)

1. Checkout & configure approved Java 25 toolchain.
2. Maven validate, compile, and static analysis (`Checkstyle` / `SpotBugs` `PROPOSED — REQUIRES APPROVAL`).
3. Run JUnit 5 unit tests.
4. Run Testcontainers integration tests (including Flyway migration verification).
5. Run dependency vulnerability scan.
6. Build immutable Docker container image tagged with Git SHA / semantic build ID.
7. Scan container image for CVEs.
8. Push image to Amazon ECR (on protected branch / release approval).

### 4.2 CD & Backward-Compatibility Rules

- Deploy to `dev` → Actuator health & smoke tests → contract tests → promote to `staging` → manual/automated approval → deploy to `prod` (ECS rolling or blue/green).
- **Consumer-Before-Producer Rule for Breaking Events / Expand-Contract for DB:** Never deploy a Kafka producer emitting incompatible events before consumers handle them, and never drop DB columns used by the previous running task version.

---

## 5. Observability, Operations & Readiness Checklist

### 5.1 Health, Logging, Metrics & Tracing

- **Spring Boot Actuator:** Expose `/actuator/health/liveness` and `/actuator/health/readiness` internally for ALB/ECS health checks. Never expose `/actuator/env`, `/actuator/beans`, or `/actuator/heapdump` publicly through the gateway.
- **Structured JSON Logging (CloudWatch):** Every log event includes `timestamp`, `service`, `environment`, `level`, `correlationId`, `traceId`, `spanId`, `path`, `errorCode`, and safe business IDs (`orderId`, `partnerId`). **Strictly redact** passwords, JWTs, API keys, raw card data, Aadhaar/PAN, and KYC files.
- **OpenTelemetry:** Propagate W3C Trace Context across Gateway, `RestClient`/`WebClient`, and Kafka headers.
- **Key Operational Alerts (`PROPOSED — REQUIRES APPROVAL`):** 5xx spike, p95/p99 latency breach, DB connection pool exhaustion, Kafka consumer lag growth, DLQ message count > 0, Razorpay reconciliation discrepancies, inventory reservation conflict spikes, repair/support SLA breaches.

### 5.2 Module Readiness Checklist (Before Integration / Production)

Derived from Section 18.2 of the architecture specification. A module is **not** ready until all items pass:
- [ ] Business scope, exclusions, and data ownership approved.
- [ ] Flyway migrations execute cleanly on empty and previous-version PostgreSQL DBs.
- [ ] OpenAPI specification generated and matches approved DTO/error contracts.
- [ ] Spring Security role, workforce permission, and ownership checks verified.
- [ ] Unit, Testcontainers integration, and duplicate-event idempotency tests pass.
- [ ] Outbox & DLQ handling verified for all produced/consumed Kafka topics.
- [ ] Structured JSON logs (with PII masking), Micrometer metrics, OpenTelemetry traces, and Actuator probes verified.
- [ ] Docker build, vulnerability scan, ECS task definition, and Secrets Manager wiring verified.
- [ ] Operational runbook (payment/shipping/KYC reconciliation & DLQ replay) documented.
