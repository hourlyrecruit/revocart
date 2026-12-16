# RevoCart Technology Stack Audit

**Audit date:** 2026-12-15
**Method:** Root/child POM inspection, application configuration, main source scan (dependencies and actual usage), test dependency scan, runtime evidence from built-JAR smoke test.

**Classification legend:**
- `IMPLEMENTED AND ACTIVELY USED` — dependency present AND business/runtime code exercises it.
- `CONFIGURED BUT NOT ACTIVELY USED` — config/beans/stubs exist but no active business behavior uses it.
- `DEPENDENCY PRESENT BUT UNUSED` — declared in POM but no meaningful code/config uses it.
- `NOT IMPLEMENTED` — capability absent from code/config.
- `PROPOSED FOR FUTURE USE` — mentioned in docs/placeholders as future work, no active implementation.

---

## 1. Platform & Foundation Stack

| Technology / Component | Version / Evidence | Classification | Notes / Evidence |
|---|---|---|---|
| Java | 25 (Temurin 25 used for verified build) | IMPLEMENTED AND ACTIVELY USED | Root POM Java/compiler config; `mvnw clean verify` with JDK 25 succeeded |
| Spring Boot | 4.1.3 (parent POM) | IMPLEMENTED AND ACTIVELY USED | All 11 modules |
| Spring Cloud | 2025.1.5 (BOM) | IMPLEMENTED AND ACTIVELY USED | Eureka, Gateway, LoadBalancer |
| Maven Wrapper / multi-module reactor | 11 modules (2 infrastructure + 9 business) | IMPLEMENTED AND ACTIVELY USED | Root `pom.xml`; no M02 module |
| Spring WebMVC | `spring-boot-starter-webmvc` in 9 services | IMPLEMENTED AND ACTIVELY USED | REST controllers in all business services |
| Spring WebFlux / Spring Cloud Gateway | `spring-cloud-starter-gateway-server-webflux` in gateway | IMPLEMENTED AND ACTIVELY USED | Gateway routing, filters, security; runtime verified |
| Spring Security OAuth2 Resource Server | `spring-boot-starter-security-oauth2-resource-server` in gateway + 9 services | IMPLEMENTED AND ACTIVELY USED | JWT decoding via JWKS (identity uses local public key for JWKS service) |
| Spring Data JPA / Hibernate | `spring-boot-starter-data-jpa` in all 9 services | **Identity: IMPLEMENTED AND ACTIVELY USED**; **Other 8: DEPENDENCY PRESENT BUT UNUSED** | Identity has 12 `@Entity` files and 12 Spring Data repositories; catalog/inventory/pricing/orders/payments/operations/support/reporting use `JdbcTemplate` and have 0 entities/repositories. `ddl-auto: validate`, `open-in-view: false` configured in all |
| JdbcTemplate | `spring-jdbc` (transitive via data-jpa starters) | IMPLEMENTED AND ACTIVELY USED | Used by 8 services (all except identity/reporting) for SQL queries/updates; reporting uses only RestClient |
| Flyway | `spring-boot-starter-flyway`, `flyway-core`, `flyway-database-postgresql` in 9 services | IMPLEMENTED AND ACTIVELY USED | 25 SQL migrations; runtime smoke applied migrations on 9 smoke DBs |
| PostgreSQL driver | `org.postgresql:postgresql` | IMPLEMENTED AND ACTIVELY USED | All 9 services; Docker PostgreSQL 5433 |
| Eureka Server | `spring-cloud-starter-netflix-eureka-server` | IMPLEMENTED AND ACTIVELY USED | `revocart-eureka` port 8761; runtime 9 apps registered |
| Eureka Client | `spring-cloud-starter-netflix-eureka-client` in gateway + 9 services | IMPLEMENTED AND ACTIVELY USED | Gateway routes use `lb://`; all services register with Eureka; internal `RestClient`s bypass Eureka using direct URLs |
| Spring Cloud LoadBalancer | `spring-cloud-starter-loadbalancer` in gateway | IMPLEMENTED AND ACTIVELY USED | Supports `lb://` routes through Eureka |
| Springdoc OpenAPI / Swagger UI | 3.2.0 | IMPLEMENTED AND ACTIVELY USED | WebMVC UI in 9 services, WebFlux UI in gateway; `/v3/api-docs` 200 OpenAPI 3.1.0 verified for identity and gateway; Swagger UI 200 |
| Bean Validation | `spring-boot-starter-validation` in 9 services; annotations only in identity + catalog | **Identity/Catalog: IMPLEMENTED AND ACTIVELY USED**; **Other 7: DEPENDENCY PRESENT BUT UNUSED for DTO validation** | `@Valid` used 15 times identity, 2 times catalog; other modules use manual service checks |
| Apache Kafka client/Spring Kafka | `spring-boot-starter-kafka` in all 9 business services | **Identity: IMPLEMENTED AND ACTIVELY USED (producer+consumer)**; **Other 8: CONFIGURED BUT NOT ACTIVELY USED / DEPENDENCY PRESENT** | Only identity has producer/consumer classes and config; others have bootstrap/group-id config and empty event package stubs. Runtime client version 4.2.2; identity consumer subscribed/partition assigned; identity outbox published events |
| Redis | `spring-boot-starter-data-redis` (identity, catalog, pricing) / `spring-boot-starter-data-redis-reactive` (gateway) | **Gateway: IMPLEMENTED AND ACTIVELY USED**; **Identity: IMPLEMENTED AND ACTIVELY USED (rate limiter with fallback)**; **Catalog/Pricing: DEPENDENCY PRESENT BUT UNUSED** | No Redis references in catalog/pricing main code; gateway Redis rate limiter with in-memory fallback; identity `StringRedisTemplate` in `AuthRateLimiter` with local fallback |
| Elasticsearch | `spring-boot-starter-data-elasticsearch` in catalog only; `spring.elasticsearch.uris` config | **DEPENDENCY PRESENT BUT UNUSED / CONFIGURED BUT NOT ACTIVELY USED** | No `ElasticsearchClient`/repository usage in catalog code; catalog search uses PostgreSQL `LIKE`; auto-configured ES health indicator calls local ES 8.17 with client compatible-with=9 header → actuator health DOWN (503) |
| MinIO / object storage | No MinIO SDK in any POM; `revocart.storage.*` endpoint/bucket/access/secret config in catalog/inventory/orders/operations/support/reporting; `.env.example` MinIO vars; Docker MinIO container | **CONFIGURED BUT NOT ACTIVELY USED** / **NOT IMPLEMENTED** (business object storage); **PROPOSED FOR FUTURE USE** | Upload implementation in operations writes local filesystem under `revocart.storage.local-upload-dir` (`REVOCART_UPLOAD_DIR`); MinIO unused by code |
| Local filesystem upload storage | `AcquisitionUploadService` in operations | IMPLEMENTED AND ACTIVELY USED | Stores attachments under local dir; size/type checks; runtime upload verified |
| Testcontainers | `spring-boot-testcontainers`, `testcontainers-junit-jupiter`, `testcontainers-postgresql` in 9 services; `testcontainers-kafka` in identity only | **Identity: IMPLEMENTED AND ACTIVELY USED**; **Other 8: CONFIGURED BUT NOT ACTIVELY USED for real IT execution** | Failsafe plugin declared only in identity; identity 41 IT tests run (Postgres/Kafka containers); other services only surefire unit tests (`ApplicationIT` classes named `*IT` are not executed without failsafe plugin) |
| Spring Boot Actuator | `spring-boot-starter-actuator` all services + infra | IMPLEMENTED AND ACTIVELY USED | health/info/metrics/prometheus exposure; health/info public; metrics/prometheus auth-protected (401 without auth on identity/gateway probes) |
| Micrometer/observability backend | No Prometheus registry/tracing dependency observed | NOT IMPLEMENTED / incomplete | Actuator exposes `prometheus` in config but no `micrometer-registry-prometheus` or tracing exporter dependency in POMs |
| Nimbus JOSE JWT | via Spring Security OAuth2 JOSE (identity uses `com.nimbusds.jose.*` in `JwtTokenProvider`) | IMPLEMENTED AND ACTIVELY USED | RS256 signing; JWKS publication; runtime JWT auth verified |
| BCrypt | `BCryptPasswordEncoder` in identity | IMPLEMENTED AND ACTIVELY USED | Passwords and 6-digit OTPs stored as BCrypt hashes; verified source |
| Opaque refresh tokens | `TokenHashUtil` SecureRandom 48 bytes + SHA-256 hex storage | IMPLEMENTED AND ACTIVELY USED | Rotation, reuse detection family revoke verified source + runtime |
| Docker Compose (local infra) | `docker/docker-compose.yml` with 5 containers: postgres, redis, kafka, minio, elasticsearch | IMPLEMENTED AND ACTIVELY USED (local only) | No application Dockerfiles or production compose/ECS/K8s manifests |
| CI/CD, ECR/ECS, production profiles | none found (no `.github`, Jenkins, Dockerfiles, `application-prod.yml`) | NOT IMPLEMENTED | Only local profile default; readiness gap |

---

## 2. Per-Module Stack Matrix

| Module | Core Application | Persistence | Security | Messaging | Cache / Search | Storage / Other | Test Stack | Module-specific status |
|---|---|---|---|---|---|---|---|---|
| `revocart-eureka` | Spring Cloud Netflix Eureka Server, Actuator | none | Security starter not declared (Eureka server only) | Kafka not declared | none | — | `spring-boot-starter-test`; 1 test | UP, 9 apps registered |
| `revocart-gateway` | WebFlux Gateway, LoadBalancer, Actuator, Springdoc WebFlux | none | Resource Server, OAuth2 JWT converter, WebFlux security | Kafka not declared | Reactive Redis + in-memory fallback rate limiter | — | `spring-boot-starter-test`, security-test, webflux-test; 16 tests incl route/security/rate-limit/error tests | IMPLEMENTED AND ACTIVELY USED; route gaps noted |
| `revocart-identity-service` | WebMVC, Validation, Springdoc WebMVC | JPA/Hibernate (12 entities, 12 repos), Flyway V1–V8 | Resource Server, BCrypt, Nimbus JWT signer/JWKS, account-state validator, auth rate limit | Spring Kafka: outbox producer + staff-offboarded consumer; Kafka test containers | Redis (rate limiter with local fallback) | — | Unit tests + Testcontainers Postgres/Kafka ITs; 137 tests (96 UT + 41 IT) | IMPLEMENTED; 2 security/error defects (logout access TTL, internal 500) |
| `revocart-catalog-search-service` | WebMVC, Validation, Springdoc WebMVC | JdbcTemplate, Flyway V1–V2 (`catalog_products`) | Resource Server; public GETs; admin role; internal token | Kafka starter/config only (no producer/consumer) | Redis starter unused; Elasticsearch starter/config unused (health breaks) | MinIO config only | 3 unit/foundation tests | Business API works; actuator health DOWN (ES mismatch) |
| `revocart-inventory-refurb-service` | WebMVC, Springdoc | JdbcTemplate, Flyway V1–V2 (6 tables) | Resource Server; admin role; public availability GET; internal token | Kafka starter/config only | none | MinIO config only; local SQL/IP | 11 unit/foundation/security tests | IMPLEMENTED BUT PARTIALLY TESTED |
| `revocart-pricing-checkout-service` | WebMVC, Springdoc | JdbcTemplate, Flyway V1–V2 (`carts`, `cart_items`) | Resource Server; `BUYER` method guards; internal token | Kafka starter/config only | Redis starter unused; MinIO config only | — | 3 unit/foundation tests | IMPLEMENTED BUT PARTIALLY TESTED |
| `revocart-order-fulfillment-service` | WebMVC, Springdoc | JdbcTemplate, Flyway V1–V2 (`orders`, `order_items`, `order_status_history`) | Resource Server; `BUYER`/`ADMIN` guards; webhook matcher (no handler); internal token | Kafka starter/config only | MinIO config only | — | 3 unit/foundation tests | IMPLEMENTED BUT PARTIALLY TESTED |
| `revocart-payment-service` | WebMVC, Springdoc | JdbcTemplate, Flyway V1–V2 (`purchase_payments`, `selling_payments`) | Resource Server; `BUYER`/`ADMIN` guards; webhook matcher (no handler); internal token | Kafka starter/config only | none | — | 3 unit/foundation tests | SIMULATED PAYMENT / DIRECT RECORDING |
| `revocart-operations-service` | WebMVC, Springdoc | JdbcTemplate (3 files), Flyway V1–V4 (8 tables) | Resource Server; `BUYER`/`ADMIN` guards; public store GETs; internal token | Kafka starter/config only | MinIO config only | Local filesystem uploads (`AcquisitionUploadService`) | 12 unit/foundation/security/status tests | IMPLEMENTED BUT PARTIALLY TESTED |
| `revocart-support-notification-service` | WebMVC, Springdoc | JdbcTemplate (2 files), Flyway V1–V2 (3 tables) | Resource Server; `BUYER`/`ADMIN`/any-role notifications; webhook matcher (no handler); internal token | Kafka starter/config only | MinIO config only | — | 3 unit/foundation tests | IMPLEMENTED BUT PARTIALLY TESTED; in-app only |
| `revocart-reporting-service` | WebMVC, Springdoc | JdbcTemplate starter present (0 usage), Flyway V1 (no domain tables) | Resource Server; `ADMIN` only; internal token | Kafka starter/config only | MinIO config only | 7 `RestClient` clients to service internal stats | 5 unit/controller/foundation suites, 8 tests | PARTIALLY IMPLEMENTED; FAILS STARTUP (`RestClient.Builder` bean missing) |

---

## 3. Classification Detail

### 3.1 IMPLEMENTED AND ACTIVELY USED
- Java 25, Spring Boot 4.1.3, Spring Cloud 2025.1.5, Maven multi-module build.
- Spring WebMVC REST services, WebFlux Spring Cloud Gateway, Eureka Server/Client, LoadBalancer.
- Spring Security OAuth2 Resource Server JWT validation at gateway and all services.
- PostgreSQL + Flyway migrations; JdbcTemplate in 8 services; JPA/Hibernate in identity only.
- Identity JWT RS256 signing/JWKS, BCrypt password/OTP hashing, opaque refresh tokens (SHA-256 hash storage), refresh rotation/reuse detection.
- Springdoc OpenAPI/Swagger UI (runtime verified identity + gateway docs).
- Actuator health/info/metrics/prometheus endpoints exposed and protected as configured.
- Gateway CORS, JWT routing, identity-header stripping/reinjection, Redis rate limiting with in-memory fallback; identity auth rate limiting.
- Identity Kafka transactional outbox producer + staff-offboarded consumer (runtime verified).
- Operations local filesystem attachments storage.
- Docker Compose local infrastructure (Postgres/Redis/Kafka/MinIO/Elasticsearch) + Postgres DB init script.
- Testcontainers Postgres/Kafka integration tests in identity (41 ITs executed via failsafe).

### 3.2 CONFIGURED BUT NOT ACTIVELY USED
- Kafka in catalog, inventory, pricing, orders, payments, operations, support, reporting: `spring-boot-starter-kafka`, `spring.kafka.bootstrap-servers` + consumer group-id config, empty `event/consumer`/`event/producer` package-info files; no listeners, templates, producers or consumers.
- Spring Kafka properties/consumer group config in services even though only identity has active Kafka code.
- MinIO storage properties (`revocart.storage.endpoint/bucket/access-key/secret-key`) in catalog, inventory, orders, operations, support, reporting — no MinIO client dependency/use.
- Elasticsearch connection config (`spring.elasticsearch.uris`) in catalog — only auto-configured health check uses it; search is SQL.
- Redis configuration in catalog/pricing (starter present, no usage) — identity/gateway actively use Redis.
- `revocart.storage.local-upload-dir` config in inventory? Only operations upload service actively uses it; other storage config is dormant.
- Validation annotations/`@Valid` are configured/used only identity/catalog; other services include validation starter but don't apply to DTOs.
- JPA starter + `ddl-auto: validate` in 8 non-identity services: Hibernate starts but no entities/JPA repositories exist.

### 3.3 DEPENDENCY PRESENT BUT UNUSED
- `spring-boot-starter-data-jpa` in catalog, inventory, pricing, orders, payments, operations, support, reporting.
- `spring-boot-starter-kafka` in catalog, inventory, pricing, orders, payments, operations, support, reporting.
- `spring-boot-starter-data-redis` in catalog, pricing.
- `spring-boot-starter-data-elasticsearch` in catalog.
- `testcontainers-kafka`, `spring-boot-starter-kafka-test` in non-identity services; failsafe/ITs not run there.
- `spring-boot-starter-validation` in services without DTO validation annotations (inventory, pricing, orders, payments, operations, support, reporting).

### 3.4 NOT IMPLEMENTED
- Real payment gateway (PSP SDK/config/credentials/HTTP calls, webhook controller/signature verification, payment status polling/reconciliation, refunds/chargebacks, settlement).
- Payout/bank/UPI transfer provider integration.
- Email/SMS/push notification delivery provider; notification record is stored in-app only.
- Elasticsearch catalog indexing/search/projection.
- MinIO/S3 object storage for acquisition uploads; antivirus/content scanning.
- Production profiles, externalized secrets manager, JWT rotation automation.
- Application Dockerfiles, production orchestration manifests (ECS/K8s), CI/CD pipelines, ECR build/push.
- Distributed tracing/metrics registry backend (Actuator endpoints only; no tracing exporter/prometheus registry dependency found).
- Rate limiting in downstream services beyond gateway (and identity auth endpoints).

### 3.5 PROPOSED FOR FUTURE USE
- Elasticsearch projection/search synchronization (documented open decision in `docs/architecture/03`, module-03).
- MinIO/S3 migration for acquisition attachments (documented proposed/requires approval).
- Payment gateway adapter, webhook signature policy, payout integration (documented open decision/proposed).
- Kafka event choreography across services / outbox beyond identity; event-driven reporting/read models (documented future enhancement decisions; package-info stubs present).
- Production resilience improvements (internal call retries/timeouts/circuit breakers, caching, reporting retries/timeouts) documented as proposed.

---

## 4. Notable Stack-Level Findings

1. **Reporting runtime wiring failure:** `ReportingService` constructor requires an injected `RestClient.Builder` bean; no `RestClient` auto-configuration/bean exists in the reporting context, causing startup `UnsatisfiedDependencyException`. Other service clients construct `RestClient.builder()` directly, which is why only reporting fails.
2. **Catalog health depends on unused Elasticsearch:** the auto-configured Elasticsearch health indicator communicates with ES 8.17 using a v9 compatibility `Accept` header produced by the resolved client, returning 503 DOWN. Because search is SQL-based, the ES dependency is unnecessary for current behavior and actively breaks health checks.
3. **Heavy unused starters:** seven/eight services carry JPA, Kafka, Redis/Elasticsearch and Kafka test dependencies without using them; this increases startup surface, attack surface, and misleads architecture/readiness assessments.
4. **Testcontainers plugins:** root Surefire runs `*Test`/`*Tests` and excludes `*IT`; only identity declares Failsafe for `*IT`. Other services' `*ApplicationIT` classes exist but are not executed by `clean verify` unless Failsafe is configured.
5. **OpenAPI runtime:** identity and gateway `/v3/api-docs` return OpenAPI 3.1.0; reporting docs/reporting endpoints are unavailable because service is down.
6. **Observability:** log pattern includes service name, correlation ID MDC, thread, logger; no sensitive values logged found. No tracing exporter observed.
