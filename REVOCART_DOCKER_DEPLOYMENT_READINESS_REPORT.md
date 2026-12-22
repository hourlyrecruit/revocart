# RevoCart — Docker Deployment Readiness Audit & Report

- **Date:** 2026-12-22
- **Repository root:** `D:\Office Projects\revocart`
- **Audited by:** inspection, read-only checks, one Maven build, and one Docker image build.
- **Scope:** 2 infrastructure applications (`revocart-eureka`, `revocart-gateway`), 9 business services, `revocart-common`, the existing `docker/docker-compose.yml` infrastructure, and the running Docker Desktop environment.
- **Changes applied by this audit:** None to code, POMs, Dockerfiles, Compose files, `.env` or secrets. This report is the only project file created. See section 12 for build artifacts and logs.

---

## 1. Executive Summary

All 11 Dockerfiles are well formed and use the same two-stage template. One image was built during this audit (`revocart-identity-service`) and the build passed. The full Maven build (`./mvnw clean verify`) passed for all 13 reactor projects with 276 tests and 0 failures.

However, the stack is **not ready to deploy all applications in Docker now**. The main reasons are:

1. **Kafka advertises `localhost:9092`** (`docker/docker-compose.yml`). Containers on the bridge network cannot use that address. Kafka producers and consumers in 4 services will fail inside containers.
2. **There is no application Compose file or container environment wiring.** All 11 apps default to `localhost` hosts and ports that only work when the app runs on the host. Inside containers, database, Redis, MinIO, internal service URLs and the Eureka server are wrong unless many environment variables are set.
3. **Only `revocart-identity-service` sets `spring.profiles.default: local`.** The other 10 apps read their Eureka settings only from the `local` profile. Without `SPRING_PROFILES_ACTIVE=local`, they try to reach Eureka at `localhost:8761` inside their own container.
4. **`.env` is tracked in Git** and holds the JWT private key, database password and bootstrap admin password. Its PEM values are multi-line without quotes, and Docker `--env-file` cannot pass such values.
5. **Security hardening is missing in Dockerfiles:** all images run as root (`USER` is not set), have no JVM memory options and no `HEALTHCHECK`.

The existing infrastructure containers, volumes and databases were not touched. The audit is **inspection-only** apart from build output and logs.

**Final status: NOT READY** (see section 15).

---

## 2. Repository Structure

Root listing (tracked source plus local-only folders):

| Path | Type | Notes |
| --- | --- | --- |
| `pom.xml` | Root Maven POM | Packaging `pom`, lists 12 child modules |
| `infrastructure/revocart-common` | Library module | Shared jar; no main class, no Dockerfile |
| `infrastructure/revocart-eureka` | App module | Dockerfile, port 8761 |
| `infrastructure/revocart-gateway` | App module | Dockerfile, port 8080 |
| `services/revocart-identity-service` | App module | Dockerfile, port 8081 |
| `services/revocart-catalog-search-service` | App module | Dockerfile, port 8083 |
| `services/revocart-inventory-refurb-service` | App module | Dockerfile, port 8084 |
| `services/revocart-pricing-checkout-service` | App module | Dockerfile, port 8085 |
| `services/revocart-order-fulfillment-service` | App module | Dockerfile, port 8086 |
| `services/revocart-payment-service` | App module | Dockerfile, port 8087 |
| `services/revocart-operations-service` | App module | Dockerfile, port 8088 |
| `services/revocart-support-notification-service` | App module | Dockerfile, port 8089 |
| `services/revocart-reporting-service` | App module | Dockerfile, port 8090 |
| `docker/docker-compose.yml` | Infrastructure Compose | 5 infra services, project name `revocart-local-infra` |
| `docker/postgres/init-databases.sql` | DB init script | Creates 8 databases; `revocart_identity` is created by `POSTGRES_DB` |
| `REVOCART-FRONTEND` | Front-end folder | Not a Maven module. Contains `node_modules` and `dist`. Not in `.dockerignore` |
| `.dockerignore` | Docker ignore | Only excludes `target`, `**/target`, `.git`, `**/.git` |
| `.env` | Local env file | **Tracked in Git**. Contains secrets. Not in `.dockerignore` |
| `.local-keys` | Local key folder | Not in `.dockerignore`, not tracked |
| `.github/workflows/ci.txt` | CI draft | Has `.txt` suffix, so GitHub Actions will not run it |
| `logs/`, `docs/`, `.idea/`, `.freebuff/`, `.cloud-attachments/` | Local/tool folders | Not in `.dockerignore` |

Module count: the root POM lists **1 library + 2 infrastructure apps + 9 services = 12 child modules**. With the root project, the Maven reactor has **13 projects**. No module is missing or wrongly referenced.

---

## 3. Maven Build Configuration

Source: root `pom.xml` and the 12 module `pom.xml` files.

| Item | Value |
| --- | --- |
| Parent | `org.springframework.boot:spring-boot-starter-parent:4.1.3` |
| Group / artifact / version | `com.revocart:revocart-backend:0.1.0-SNAPSHOT` |
| Packaging | `pom` |
| Java version | `java.version = 25`, `maven.compiler.release = 25` |
| Enforcer | `maven-enforcer-plugin:3.5.0`, `requireJavaVersion [25,)`, `fail=true` |
| Spring Cloud | `2025.1.5` (BOM import) |
| springdoc | `3.2.0` |
| Surefire | Includes `**/*Test.java`, `**/*Tests.java`; excludes `**/*IT.java` |
| Failsafe | `integration-test` + `verify`, includes `**/*IT.java`; declared in 3 module POMs |
| Spring Boot plugin | `spring-boot-maven-plugin` in all 11 application modules and in `pluginManagement` |
| Encoding | UTF-8 |

Reactor build order from the root POM (also the order used by `clean verify`):

1. `revocart-backend` (parent)
2. `infrastructure/revocart-common`
3. `infrastructure/revocart-eureka`
4. `infrastructure/revocart-gateway`
5. `services/revocart-identity-service`
6. `services/revocart-catalog-search-service`
7. `services/revocart-inventory-refurb-service`
8. `services/revocart-pricing-checkout-service`
9. `services/revocart-order-fulfillment-service`
10. `services/revocart-payment-service`
11. `services/revocart-operations-service`
12. `services/revocart-support-notification-service`
13. `services/revocart-reporting-service`

Common module relationships:

- All 9 services depend on `com.revocart:revocart-common:${project.version}`.
- `revocart-eureka` and `revocart-gateway` do **not** depend on `revocart-common`.
- All modules use `<relativePath>../../pom.xml</relativePath>` to the root POM.
- `revocart-common` is a plain jar (no main class, no Dockerfile). It is installed or built in the reactor before any service.

Build-together support: the root project builds all modules in one command. `./mvnw clean verify` succeeded during this audit (section 12).

Failsafe coverage gap (not a build failure):

- Failsafe is declared in `revocart-identity-service`, `revocart-order-fulfillment-service` and `revocart-support-notification-service` only.
- The `*ApplicationIT` classes in catalog-search, inventory-refurb, operations, payment, pricing-checkout and reporting are **excluded by Surefire and never run** in `verify`.
- `CheckoutFlowIntegrationTest` in pricing-checkout matches neither surefire include (`*Test`/`*Tests`) nor failsafe include (`*IT`), so it never runs.
- `README.md` says only identity runs integration tests. That statement is out of date now: three modules run failsafe ITs.

---

## 4. Dockerfile Audit — All 11 Applications

All 11 Dockerfiles use the same template:

```dockerfile
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY pom.xml .
COPY infrastructure ./infrastructure
COPY services ./services
RUN mvn -q -pl <module> -am package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /workspace/<module>/target/*.jar app.jar
EXPOSE <port>
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

| Application | Dockerfile | `-pl` module | Port in Dockerfile | Port in `application.yml` | Match |
| --- | --- | --- | ---: | ---: | --- |
| Eureka | `infrastructure/revocart-eureka/Dockerfile` | `infrastructure/revocart-eureka` | 8761 | 8761 | Yes |
| API Gateway | `infrastructure/revocart-gateway/Dockerfile` | `infrastructure/revocart-gateway` | 8080 | 8080 | Yes |
| Identity | `services/revocart-identity-service/Dockerfile` | `services/revocart-identity-service` | 8081 | 8081 | Yes |
| Catalog & Search | `services/revocart-catalog-search-service/Dockerfile` | `services/revocart-catalog-search-service` | 8083 | 8083 | Yes |
| Inventory & Refurb | `services/revocart-inventory-refurb-service/Dockerfile` | `services/revocart-inventory-refurb-service` | 8084 | 8084 | Yes |
| Pricing & Checkout | `services/revocart-pricing-checkout-service/Dockerfile` | `services/revocart-pricing-checkout-service` | 8085 | 8085 | Yes |
| Order & Fulfillment | `services/revocart-order-fulfillment-service/Dockerfile` | `services/revocart-order-fulfillment-service` | 8086 | 8086 | Yes |
| Payment | `services/revocart-payment-service/Dockerfile` | `services/revocart-payment-service` | 8087 | 8087 | Yes |
| Operations | `services/revocart-operations-service/Dockerfile` | `services/revocart-operations-service` | 8088 | 8088 | Yes |
| Support & Notification | `services/revocart-support-notification-service/Dockerfile` | `services/revocart-support-notification-service` | 8089 | 8089 | Yes |
| Reporting | `services/revocart-reporting-service/Dockerfile` | `services/revocart-reporting-service` | 8090 | 8090 | Yes |

Checklist result for each Dockerfile:

| Check | Result | Evidence / note |
| --- | --- | --- |
| Build context | **Repo root required** | `COPY pom.xml .`, `COPY infrastructure`, `COPY services` need the root as context. This works only when the build is run as `docker build -f <module>/Dockerfile .` from the root. No Compose file sets this yet. |
| Maven module selection | Correct | Each `-pl` matches its own module path. `-am` also builds `revocart-common`. |
| JDK / runtime version | Correct | Build image `maven:3.9-eclipse-temurin-25` runs Maven 3.9.16 on Java 25.0.4.1 (verified inside the image). Runtime image `eclipse-temurin:25-jre` runs Java 25.0.5.1 (verified in the built identity image). Enforcer `[25,)` is satisfied. |
| JAR path | Correct | Spring Boot repackage writes `<module>/target/<artifact>-0.1.0-SNAPSHOT.jar`; the old jar becomes `.jar.original`, which does not match `*.jar`. The identity build copied one jar as expected. |
| Multi-stage | Yes | Separate build stage and small JRE runtime stage. |
| Runtime user / permissions | **Missing** | No `USER` instruction. The container runs as `root` (verified: `Config.User` is empty in the built image). |
| Exposed ports | Correct | Each `EXPOSE` matches `server.port`. `EXPOSE` does not publish ports. |
| JVM memory config | **Missing** | No `JAVA_TOOL_OPTIONS`, `JAVA_OPTS` or `-Xmx` in any Dockerfile or Compose. The JVM uses the container memory limit; no limits are set anywhere. |
| Startup command | Correct | `java -jar /app/app.jar`. No profile or env is set in the Dockerfile, so runtime config must come from the container environment. |
| Root multi-module compatibility | Yes | Root POM, `infrastructure` (including common) and `services` are copied. `-DskipTests` still compiles test sources, so test dependencies are downloaded too. |
| Maven wrapper | Minor difference | Dockerfiles use `mvn` from the image (3.9.16). Local builds use `./mvnw` (3.9.11). `mvnw`/`.mvn` are not copied. |
| `HEALTHCHECK` | Missing | Health must be defined in Compose (all apps expose `/actuator/health`). |

Build verification of Dockerfiles:

- **Built:** `revocart-identity-service:audit` from `services/revocart-identity-service/Dockerfile` with root context. **Result: success** (exit 0, about 90 s). Final image size 709 MB, Java 25.0.5.1, user = root, `EXPOSE 8081`.
- **Not built in this audit:** the other 10 images. They use the identical template with only the module path and port changed, and were verified by inspection only.
- A local image `revocart-identity:test` (709 MB, created 5 days before this audit) already exists. It has the same runtime shape: `java -jar /app/app.jar`, root user.

---

## 5. Docker Build Context Analysis

- **Root `.dockerignore`** (`.dockerignore`, 4 lines): excludes `target`, `**/target`, `**/target/**`, `.git`, `**/.git`. Nothing else.
- **Module-level `.dockerignore` files:** none exist (checked with glob).
- **Context for each image:** repository root. A build from a module folder will fail because `COPY pom.xml .`, `COPY infrastructure` and `COPY services` are not present there.
- **Required Maven files present:** yes. Root `pom.xml` (parent for all modules), `infrastructure/revocart-common` (dependency) and `services` are copied. `mvn -am` builds common before the selected module.
- **Observed context size:** Docker Desktop uses BuildKit. The identity build transferred **2.96 MB** of context, and only the files needed by the `COPY` lines were sent. BuildKit lazy transfer avoids sending unused files in normal use.
- **Unnecessary or sensitive files not ignored:**
  - `.env` (tracked in Git, contains secrets)
  - `.local-keys/` (local key files)
  - `REVOCART-FRONTEND/` (has `node_modules`, `dist`, screenshots, tests)
  - `logs/`, `docs/`, `.idea/`, `.freebuff/`, `.cloud-attachments/`, `README.md`, `RUN_COMMANDS.md`, scripts
  - No Dockerfile copies these into an image, so they do not enter the final image. But with the classic builder (`DOCKER_BUILDKIT=0`), Docker sends the full context (whole repo, including `.env` and keys) to the daemon.
- **Build cost:** each Dockerfile copies the full `services` tree (all 9 modules, about 4.5 MB without `target`) and runs Maven with an empty local repository. Each of the 11 images downloads Maven dependencies again. No `--mount=type=cache` for `~/.m2` is used. Identity Maven layer took about 72 s in the observed build (fast mirror/connection); expect repeated cost for all 11.
- **Secrets in images:** no Dockerfile copies `.env` or `.local-keys`. Secrets must be passed at runtime.

---

## 6. Application Configuration Analysis

### 6.1 Configuration files inspected

- `infrastructure/revocart-eureka/src/main/resources/application.yml`, `application-local.yml`
- `infrastructure/revocart-gateway/src/main/resources/application.yml`, `application-local.yml`
- `services/revocart-*-service/src/main/resources/application.yml`, `application-local.yml` (9 services)

No `src/test/resources` files exist in any module.

### 6.2 Profiles

| App | `spring.profiles.default` | Eureka client config location |
| --- | --- | --- |
| `revocart-identity-service` | `local` (set in `application.yml`) | `application-local.yml` |
| Other 8 services | **Not set** | `application-local.yml` only |
| `revocart-gateway` | **Not set** | `application-local.yml` only |
| `revocart-eureka` | **Not set** | Server config (`register-with-eureka: false`, `fetch-registry: false`) is in `application-local.yml` only |

Impact: a container started without `SPRING_PROFILES_ACTIVE=local` has no `eureka.client.service-url` entry. Spring Cloud Eureka client then uses its built-in default `http://localhost:8761/eureka/`, which is the container itself. Eureka registration, gateway `lb://` routing and `prefer-ip-address` then do not work as configured locally.

With the `local` profile, the Eureka URL is `${EUREKA_SERVER_URL:http://localhost:8761/eureka/}` and `eureka.instance.prefer-ip-address: true` is set. Both are correct for Docker when `EUREKA_SERVER_URL` points to the Eureka container. Container IPs change on restart, but the service re-registers with Eureka on start.

### 6.3 Per-service configuration summary

| App | DB (URL suffix) | Redis | Kafka | MinIO | Internal URLs / JWK | Health |
| --- | --- | --- | --- | --- | --- | --- |
| Eureka | None | No | No | No | None | `health,info`; probes enabled |
| Gateway | None | `spring.data.redis` (`REDIS_HOST`, `REDIS_PORT`) | No | No | JWK (`REVOCART_JWT_PUBLIC_KEY_JWK_URI`); routes `lb://revocart-*`; Swagger URLs hard-coded `http://localhost:<port>` in `application-local.yml` | `health,info,metrics,prometheus`; Redis health disabled by default (`REVOCART_REDIS_HEALTH_ENABLED:false`) |
| Identity | `revocart_identity` | Yes (`spring.data.redis`) | Yes (consumer + outbox relay) | No | JWK issuer; `REVOCART_SUPPORT_URL`; JWT PEM keys | `health,info,metrics,prometheus`; probes enabled |
| Catalog & Search | `revocart_catalog_search` | Yes | Starter present (unused) | `MINIO_ENDPOINT`, bucket, keys | JWK; `MINIO_*` | Same |
| Inventory & Refurb | `revocart_inventory_refurb` | No | Starter present | `MINIO_*`; local upload dir `./data/uploads/acquisition` | JWK; `REVOCART_CATALOG_URL` | Same |
| Pricing & Checkout | `revocart_pricing_checkout` | Yes | Starter present | No | JWK; `REVOCART_CATALOG_URL`, `REVOCART_INVENTORY_URL`, `REVOCART_ORDER_URL` | Same |
| Order & Fulfillment | `revocart_order_fulfillment` | No | Yes (outbox relay) | `MINIO_*` | JWK; `REVOCART_INVENTORY_URL`, `REVOCART_PAYMENT_URL`, `REVOCART_PRICING_URL` | Same |
| Payment | `revocart_payments` | No | Starter present | No | JWK; Razorpay URLs/keys (external) | Same |
| Operations | `revocart_operations` | No | Yes (outbox relay) | Storage type `local` by default, `MINIO_*` present | JWK; `REVOCART_INVENTORY_URL`, `REVOCART_PAYMENT_URL`, `REVOCART_PRICING_URL`, `REVOCART_SUPPORT_URL`, `REVOCART_ORDER_URL` | Same |
| Support & Notification | `revocart_support_notification` | No | Yes (notification consumer) | `MINIO_*` | JWK; `REVOCART_ORDER_URL`, `REVOCART_PAYMENT_URL` | Same |
| Reporting | `revocart_reporting` | No | Starter present | `MINIO_*` | JWK; `REVOCART_IDENTITY_URL`, `REVOCART_CATALOG_URL`, `REVOCART_INVENTORY_URL`, `REVOCART_ORDER_URL`, `REVOCART_PAYMENT_URL`, `REVOCART_OPERATIONS_URL`, `REVOCART_SUPPORT_URL` | Same |

Shared defaults in every service `application.yml`:

- Datasource: `jdbc:postgresql://${POSTGRES_HOST:localhost}:${POSTGRES_PORT:5432}/<db>`, username `${POSTGRES_USER:revocart}`, password `${POSTGRES_PASSWORD:}` in base profile; in `local` profile password defaults to `revocart_local_change_me`.
- `spring.jpa.hibernate.ddl-auto: validate`, `open-in-view: false`.
- Hikari: max pool 10, min idle 2, connect timeout 5000 ms.
- Kafka: `bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}`, consumer group = app name, `auto-offset-reset: earliest`.
- Redis (where used): `${REDIS_HOST:localhost}`, `${REDIS_PORT:6379}`.
- MinIO: `${MINIO_ENDPOINT:http://localhost:9000}`, bucket `${MINIO_BUCKET:revocart-local-media}`, `${MINIO_ACCESS_KEY:}`, `${MINIO_SECRET_KEY:}`.
- JWK set URI: `${REVOCART_JWT_PUBLIC_KEY_JWK_URI:http://localhost:8081/api/v1/auth/.well-known/jwks.json}`.
- Internal token: `${REVOCART_INTERNAL_TOKEN:revocart-local-internal-token}`.
- Actuator: endpoints `health,info,metrics,prometheus`, health probes enabled, `show-details: when_authorized`.

### 6.4 What works locally but fails inside containers unless overridden

The current `.env` (values not printed except non-secret connection values) contains host-oriented values: `POSTGRES_HOST=localhost`, `POSTGRES_PORT=5433`, `POSTGRES_USER=postgres`, `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`, `REDIS_HOST=localhost`, `REDIS_PORT=6379`, `ELASTICSEARCH_URIS=http://localhost:9200`, `MINIO_ENDPOINT=http://localhost:9000`, `EUREKA_SERVER_URL=http://localhost:8761/eureka/`, `REVOCART_JWT_PUBLIC_KEY_JWK_URI=http://localhost:8081/...`. These are correct for host-run apps (`run-all-services.sh`). They are wrong for containers because `localhost` inside a container is that container.

Required container environment (proposed values using container names/service discovery, not applied):

| Need | Environment variables | Notes |
| --- | --- | --- |
| Profile | `SPRING_PROFILES_ACTIVE=local` | Needed for all 11 apps unless the equivalent Eureka env is set directly. Identity already defaults to it. |
| Database | `POSTGRES_HOST=postgres`, `POSTGRES_PORT=5432`, `POSTGRES_USER=postgres`, `POSTGRES_PASSWORD=<secret>` | Port 5432 is the container port. The host mapping is 5433. |
| Redis | `REDIS_HOST=redis`, `REDIS_PORT=6379` | Identity, catalog-search, pricing-checkout, gateway. |
| Kafka | `KAFKA_BOOTSTRAP_SERVERS=kafka:<internal-port>` | Needs a Kafka listener fix first (section 8). |
| MinIO | `MINIO_ENDPOINT=http://minio:9000`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET` | Catalog, inventory, order, operations, support, reporting. |
| Eureka | `EUREKA_SERVER_URL=http://eureka:8761/eureka/` | Gateway and all services. |
| JWK set | `REVOCART_JWT_PUBLIC_KEY_JWK_URI=http://revocart-identity-service:8081/api/v1/auth/.well-known/jwks.json` | Gateway and 8 services (not identity). |
| Internal URLs | `REVOCART_*_URL` per table in 6.3 with container names | Replace every `http://localhost:<port>`. |
| Identity keys | `REVOCART_JWT_PRIVATE_KEY_PEM`, `REVOCART_JWT_PUBLIC_KEY_PEM`, `REVOCART_JWT_KEY_ID`, `REVOCART_JWT_ISSUER` | See PEM issue below. |
| Operations storage | `REVOCART_STORAGE_TYPE=s3` + `MINIO_*`, or mount a volume and set `REVOCART_UPLOAD_DIR` | Default `local` writes inside the container. |

Notes:

- **Database user mismatch:** the running PostgreSQL container has login role `postgres` (checked with `pg_roles`). The app `application.yml` default is `revocart`. `.env` sets `POSTGRES_USER=postgres` and the local scripts load it. A container without the variable would fail authentication.
- **JWT PEM values in `.env`:** `REVOCART_JWT_PRIVATE_KEY_PEM` and `REVOCART_JWT_PUBLIC_KEY_PEM` are stored as multi-line base64 without `-----BEGIN/END` lines and without quotes. Bash `source` handles this. Docker `--env-file` does not support unquoted multi-line values. `JwtTokenProvider.parsePrivateKey()` / `parsePublicKey()` strip the headers and all whitespace, so a single-line base64 value works equally well. If the keys are absent, identity generates an ephemeral RSA key pair on each start (log warning). That breaks token continuity across restarts.
- **Health check dependencies:** every service's `/actuator/health` includes datasource and Redis health contributors where those clients are on the classpath. A wrong DB or Redis host makes health return 503, even when the HTTP server is up. This is useful as a readiness check but depends on correct container env.
- **Actuator access:** `/actuator/health/**` and `/actuator/info` are `permitAll()` in every service `SecurityConfig` and `GatewaySecurityConfig`. Eureka has no Spring Security dependency and exposes `health,info`. Health probes are enabled in all 11 `application.yml` files.
- **Unused pieces:** Elasticsearch is no longer referenced by any service configuration or dependency (catalog-search uses PostgreSQL search; the Elasticsearch dependency was removed earlier). `.env` still has `ELASTICSEARCH_URIS` and the infra Compose still runs Elasticsearch. Kafka starter is present in 8 services but Kafka is used only by identity, order-fulfillment, operations and support-notification. MinIO properties exist in 6 services; only operations has an actual S3 client dependency (`software.amazon.awssdk:s3`), and its default storage type is `local`.
- **Gateway Swagger URLs** point to `http://localhost:<port>` (browser-side links). These work only when the user's browser is on the same machine and those ports are reachable. Minor.

---

## 7. Database and Flyway Analysis

Database-per-service is in `docker/postgres/init-databases.sql` and in each service's `application.yml`. Actual databases listed from the running `revocart-postgres` container (`pg_database`):

`postgres`, `revocart_catalog_search`, `revocart_identity`, `revocart_inventory_refurb`, `revocart_operations`, `revocart_order_fulfillment`, `revocart_partner_procurement`, `revocart_payments`, `revocart_pricing_checkout`, `revocart_reporting`, `revocart_support_notification`, `template0`, `template1`.

| Service | Configured database | Exists in Postgres | Flyway migrations (`classpath:db/migration`) |
| --- | --- | --- | ---: |
| Identity | `revocart_identity` | Yes | 12 (V1–V12) |
| Catalog & Search | `revocart_catalog_search` | Yes | 5 (V1–V5) |
| Inventory & Refurb | `revocart_inventory_refurb` | Yes | 4 (V1–V4) |
| Pricing & Checkout | `revocart_pricing_checkout` | Yes | 4 (V1–V4) |
| Order & Fulfillment | `revocart_order_fulfillment` | Yes | 7 (V1–V7) |
| Payment | `revocart_payments` | Yes | 4 (V1–V4) |
| Operations | `revocart_operations` | Yes | 7 (V1–V7) |
| Support & Notification | `revocart_support_notification` | Yes | 7 (V1–V7) |
| Reporting | `revocart_reporting` | Yes | 2 (V1–V2) |

Total migration files: **52** across the 9 services. (Older docs say 46; 52 is the current count.)

Flyway behavior:

- All 9 services have `spring.flyway.enabled: true`, `locations: classpath:db/migration`, and `spring.jpa.hibernate.ddl-auto: validate`. Migrations run automatically on startup before JPA validates the schema.
- All required Flyway dependencies are present: `spring-boot-starter-flyway`, `flyway-core`, `flyway-database-postgresql`, `postgresql` (runtime).
- Migrations were exercised during `./mvnw clean verify` by Testcontainers tests against `postgres:17-alpine` (the same image tag as the running infra container): every module's repository/application tests start a PostgreSQL container and run Flyway. `FlywayUpgradeIT` in identity also passed (upgrade path check).
- Migrations were **not** exercised against the running `revocart-postgres` databases during this audit, and no application was started in a container. At container start, Flyway will apply any pending migrations to each service database.
- DB names in app configs match the actual Postgres databases and the init script. No duplicate database name in the actual list (the example list in the task description had a duplicate `revocart_pricing_checkout`; the real list has each database once).
- Retired M02 Partner Procurement: the legacy database **`revocart_partner_procurement` exists** in the running Postgres container. No application `application*.yml`, `init-databases.sql`, gateway route or active Maven module references it; only documentation and historical identity migrations mention the retired module (identity V1/V3/V5 legacy seed data, V8 role consolidation). The database was read only and left unchanged.
- The PostgreSQL container publishes port `5433:5432` on `0.0.0.0` (see issues).

---

## 8. Kafka and Docker Networking Analysis

### 8.1 Kafka advertised listener — blocker

Evidence:

- `docker/docker-compose.yml`, service `kafka`:
  - `KAFKA_LISTENERS: PLAINTEXT://:9092,CONTROLLER://:9093`
  - `KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092`
  - `KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER`, `KAFKA_CONTROLLER_QUORUM_VOTERS: 1@kafka:9093`
- `docker inspect revocart-kafka` shows the same `KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://localhost:9092`.
- Inside the container, `/opt/kafka/config/server.properties` has `advertised.listeners=PLAINTEXT://localhost:9092` and `listeners=PLAINTEXT://:9092,CONTROLLER://:9093`.

Effect: a Kafka client in another container can connect to `kafka:9092`, but the broker's metadata response tells it to use `localhost:9092`. The client then tries its own container's loopback and fails. This is standard Kafka behavior, not a guess about this image. Result: identity outbox relay and staff-offboarded consumer, order-fulfillment and operations outbox relays, and support-notification consumer cannot work in containers. Apps with unused Kafka starter may still start, but any Kafka use fails. Whether service startup itself fails or only the Kafka flows fail was **not tested in containers** (services were not started).

Required correction (proposed, not applied): configure two listeners — an internal one advertised as `kafka:9092` (or `kafka:29092`) for containers, and an external one advertised as `localhost:9092` (or `localhost:29092`) for host tools. Example:

```yaml
KAFKA_LISTENERS: INTERNAL://:29092,EXTERNAL://:9092,CONTROLLER://:9093
KAFKA_ADVERTISED_LISTENERS: INTERNAL://kafka:29092,EXTERNAL://localhost:9092
KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: CONTROLLER:PLAINTEXT,INTERNAL:PLAINTEXT,EXTERNAL:PLAINTEXT
KAFKA_INTER_BROKER_LISTENER_NAME: INTERNAL
```

Containers then use `KAFKA_BOOTSTRAP_SERVERS=kafka:29092`; host tools keep `localhost:9092`. Applying this requires editing `docker/docker-compose.yml` and recreating the `revocart-kafka` container. That was not done because of the safety rules. The named volume `revocart_kafka_data` would be kept.

### 8.2 Docker network

- Existing network: `revocart-local-infra_revocart-net` (bridge). Compose sets `name: revocart-local-infra`, so the network is named after the project and the network key `revocart-net`.
- It can be reused by application containers. Verified from a temporary test container joined to this network (`alpine:3.20`, removed after the test):

| Hostname | Resolves inside the network |
| --- | --- |
| `postgres` | Yes (172.19.0.4) |
| `kafka` | Yes (172.19.0.3) |
| `redis` | Yes (172.19.0.2) |
| `minio` | Yes (172.19.0.6) |
| `elasticsearch` | Yes (172.19.0.5) |

So the existing Compose network aliases (`postgres`, `kafka`, `redis`, `minio`, `elasticsearch`) work from any container that joins the network. No new network is required. A new application Compose file can declare:

```yaml
networks:
  revocart-net:
    external: true
    name: revocart-local-infra_revocart-net
```

and give the applications service names such as `eureka`, `revocart-identity-service`, etc., so container DNS names match the env values in section 6.4. Applications must not be started until the Kafka listener change and env wiring are approved and in place.

### 8.3 Published infrastructure ports

`docker/docker-compose.yml` publishes all infrastructure ports on all host interfaces (`0.0.0.0`):

- PostgreSQL `5433:5432`
- Redis `6379:6379`
- Kafka `9092:9092`
- MinIO `9000:9000`, `9001:9001`
- Elasticsearch `9200:9200`

`docker ps` confirms `0.0.0.0:5433->5432/tcp`, `[::]:5433->5432/tcp`, etc. On a shared network, these services are reachable from other machines unless the host firewall blocks them. The safety requirement says not to expose these ports publicly. Proposed correction: bind them to loopback only, for example `"127.0.0.1:5433:5432"`. Not changed.

---

## 9. Eureka and API Gateway Analysis

### Eureka (`infrastructure/revocart-eureka`)

- `server.port: 8761`, `spring.application.name: revocart-eureka`.
- `application.yml`: actuator exposes `health,info`; health probes enabled; no Spring Security on classpath, so `/actuator/health` is open.
- `application-local.yml`:
  - `eureka.instance.hostname: localhost`
  - `eureka.client.register-with-eureka: false`, `fetch-registry: false`
  - `eureka.client.service-url.defaultZone: http://${eureka.instance.hostname}:${server.port}/eureka/`
  - `eureka.server.enable-self-preservation: true`, `wait-time-in-ms-when-sync-empty: 0`
- In Docker, the server must run with `SPRING_PROFILES_ACTIVE=local` (or equivalent env) so it does not try to register or fetch from `localhost`. `hostname: localhost` is harmless here because the server does not register itself.
- The server is not built on `revocart-common`; its Dockerfile uses the same root-context pattern.

### API Gateway (`infrastructure/revocart-gateway`)

- Reactive Spring Cloud Gateway on port 8080; routes to all 9 services by Eureka discovery name (`lb://revocart-identity-service`, `lb://revocart-catalog-search-service`, `lb://revocart-inventory-refurb-service`, `lb://revocart-pricing-checkout-service`, `lb://revocart-order-fulfillment-service`, `lb://revocart-payment-service`, `lb://revocart-operations-service`, `lb://revocart-support-notification-service`, `lb://revocart-reporting-service`). Route `uri` values can be overridden with `REVOCART_*_URI` env vars.
- No retired M02 route exists; `GatewayRouteConfigurationTest` passed.
- Requires: Eureka (`SPRING_PROFILES_ACTIVE=local` or `EUREKA_SERVER_URL`), Redis (`REDIS_HOST`, `REDIS_PORT`) for rate limiting, and identity JWK set URI (`REVOCART_JWT_PUBLIC_KEY_JWK_URI`) for JWT validation.
- Redis health indicator is disabled by default in gateway (`REVOCART_REDIS_HEALTH_ENABLED:false`), so gateway health stays UP even if Redis is misconfigured; rate limiting would still need Redis.
- Gateway starts after Eureka and the services so `lb://` names resolve immediately.

Service discovery conclusion: with the `local` profile, services register with their container IP (`prefer-ip-address: true`) on the shared bridge network. Gateway and services can reach each other through Eureka, and internal clients use direct base URLs (`REVOCART_*_URL`), not Eureka. Both work on the shared network.

---

## 10. Docker Deployment Sequence

Recommended order (applies after the corrections in section 14 are approved and applied):

1. **Infrastructure** — already running and healthy: `docker compose -f docker/docker-compose.yml ps` shows `revocart-postgres`, `revocart-redis`, `revocart-kafka`, `revocart-minio`, `revocart-elasticsearch` as healthy. Do not rebuild or restart them during this audit. Kafka needs the listener correction before containerized apps use Kafka.
2. **Build images** — from the repo root, one image per app:
   `docker build -f <module>/Dockerfile -t revocart-<name>:local .`
   (or a Compose `build:` block with `context: .` and `dockerfile:` per service).
3. **Eureka Server** — join the existing `revocart-local-infra_revocart-net` network, set `SPRING_PROFILES_ACTIVE=local`, wait for `/actuator/health` HTTP 200 on port 8761.
4. **Business services** — join the same network, set the container environment from section 6.4. Recommended start order (identity first because other services fetch its JWKS):
   1. `revocart-identity-service` (8081)
   2. `revocart-catalog-search-service` (8083)
   3. `revocart-inventory-refurb-service` (8084)
   4. `revocart-pricing-checkout-service` (8085)
   5. `revocart-payment-service` (8087)
   6. `revocart-order-fulfillment-service` (8086)
   7. `revocart-operations-service` (8088)
   8. `revocart-support-notification-service` (8089)
   9. `revocart-reporting-service` (8090)
   Wait for each `/actuator/health` HTTP 200 before the next start.
5. **API Gateway** (8080) — last, with the same profile and env.

Port exposure: publish **only the gateway port 8080** to the host (`127.0.0.1:8080:8080` is enough for a laptop). Do not publish ports 8081–8090 or 8761 unless an operator needs local access; if needed, bind to `127.0.0.1`. Use `expose:` (internal) for service ports rather than `ports:`.

Networking: reuse the existing network; no new network is needed. All 11 application containers must attach to `revocart-local-infra_revocart-net`.

Deployment readiness at present: images can be built; **step 4 cannot work correctly yet** because of the Kafka listener and missing container env wiring.

---

## 11. Laptop Resource Assessment

### Observed environment (measured)

- Docker Engine inside Docker Desktop: 4 CPUs, **6,448 MiB (6.45 GiB) memory limit**; this is the WSL2 VM limit, not the 16 GB host RAM.
- Current infrastructure usage (`docker stats --no-stream`):

| Container | Observed memory |
| --- | ---: |
| `revocart-postgres` | 89.99 MiB |
| `revocart-redis` | 8.75 MiB |
| `revocart-kafka` | 875.5 MiB (default heap, no `KAFKA_HEAP_OPTS` set) |
| `revocart-minio` | 225.1 MiB |
| `revocart-elasticsearch` | 1.03 GiB (compose sets `-Xms512m -Xmx512m`; process RSS is higher) |
| **Total running infra** | **about 2.2 GiB** |

The host has 16 GB RAM; Windows, Docker Desktop UI and any IDE/browser also need memory outside the Docker VM. Docker Desktop is already using about 2.2 GiB of its 6.45 GiB limit for infrastructure alone.

### Reasonable memory allocations (recommended caps)

| Component | Recommended heap / tuning | Suggested container limit | Expected steady memory |
| --- | --- | --- | ---: |
| PostgreSQL | default `shared_buffers` 128 MB | 512 MiB | 100–250 MiB |
| Redis | `maxmemory 64mb` optional | 128 MiB | 10–60 MiB |
| Kafka | `KAFKA_HEAP_OPTS=-Xms256m -Xmx512m` | 768 MiB | 450–650 MiB |
| MinIO | none | 256 MiB | 100–230 MiB |
| Elasticsearch | unused by all apps; stop it, or keep `-Xms512m -Xmx512m` | 768 MiB if kept | 1.0 GiB if kept; 0 if stopped |
| Eureka | `-Xmx256m` | 512 MiB | 250–350 MiB |
| API Gateway | `-Xmx384m` | 512 MiB | 300–400 MiB |
| 9 Spring Boot services | `-Xmx256m` each (`JAVA_TOOL_OPTIONS`) | 384 MiB each | 250–350 MiB each, 2.3–3.2 GiB total |

Totals:

- Infrastructure without Elasticsearch: about 0.7–1.2 GiB.
- 11 application containers with capped heaps: about 2.6–3.6 GiB.
- **Whole stack: about 3.5–4.8 GiB inside Docker.** That fits the current 6.45 GiB limit only if Elasticsearch is stopped and JVM heaps are capped. With Elasticsearch left running, the stack is about 4.5–5.8 GiB, leaving too little headroom for the Windows host and build tasks; builds inside containers would add another 1–2 GiB temporarily.

Image disk use: the identity runtime image is 709 MB. Eleven similar images are about 7–8 GB, plus base images (~694 MB for Maven, ~250 MB for Temurin JRE) and more if Elasticsearch image (2.02 GB) is kept. The laptop has about 477 GB total storage, so disk is not a blocker.

### Recommended resource-efficient startup strategy

1. Keep Docker Desktop memory at 6–8 GB (current 6.45 GB is workable with tuning).
2. Stop the unused Elasticsearch container while running the app stack (no service uses it). Keep its volume; `docker compose -f docker/docker-compose.yml stop elasticsearch` is enough. This saves about 1 GiB.
3. Lower Kafka heap (`KAFKA_HEAP_OPTS=-Xms256m -Xmx512m`) and default service heaps (`JAVA_TOOL_OPTIONS=-Xms128m -Xmx256m`) in the app Compose file; set container `mem_limit`.
4. For daily development, do not run all 11 apps as containers. Start only the services needed for the task (for example identity, catalog-search, gateway) or run apps from the host with `run-all-services.sh` while keeping infrastructure in Docker.
5. Build images one at a time or with Compose cache reuse; do not run 11 parallel image builds on the 4-CPU VM.
6. Start the full stack only for demo or integration checks, with Elasticsearch stopped.

This is an estimate; actual memory use of the app containers was not measured because no application container was started.

---

## 12. Build Verification Results

### Maven build

Command (JDK 25 set via `JAVA_HOME` to `C:\Users\jiten\.jdks\temurin-25`):

```bash
export JAVA_HOME='C:\Users\jiten\.jdks\temurin-25'
export PATH="$JAVA_HOME/bin:$PATH"
./mvnw clean verify
```

Result: **BUILD SUCCESS**, exit code 0, total time **15 min 34 s**.

| Module | Result | Time |
| --- | --- | --- |
| `revocart-backend` | SUCCESS | 1.1 s |
| `revocart-common` | SUCCESS | 12.0 s |
| `revocart-eureka` | SUCCESS | 18.8 s |
| `revocart-gateway` | SUCCESS | 33.3 s |
| `revocart-identity-service` | SUCCESS | 5 min 45 s |
| `revocart-catalog-search-service` | SUCCESS | 46.3 s |
| `revocart-inventory-refurb-service` | SUCCESS | 45.4 s |
| `revocart-pricing-checkout-service` | SUCCESS | 59.4 s |
| `revocart-order-fulfillment-service` | SUCCESS | 1 min 35 s |
| `revocart-payment-service` | SUCCESS | 51.9 s |
| `revocart-operations-service` | SUCCESS | 54.3 s |
| `revocart-support-notification-service` | SUCCESS | 2 min 13 s |
| `revocart-reporting-service` | SUCCESS | 35.8 s |

Tests: **276 tests ran, 0 failures, 0 errors, 0 skipped**. Counts per module: common 8; eureka 1; gateway 16; identity 115 unit + 48 integration; catalog 3; inventory 11; pricing 6; order 12 + 2 integration; payment 8; operations 27; support 9 + 2 integration; reporting 8.

Integration test classes executed (via Failsafe, Testcontainers with Docker): 10 in identity (`AdminBootstrapIT`, `AdminLockoutIT`, `AuthRateLimitIT`, `StaffOffboardedConsumerIT`, `OutboxClaimingIT`, `OutboxReplayIT`, `FlywayUpgradeIT`, `IdentityAuthFlowIT`, `IdentitySecurityDefectIT`, `IdentityServiceApplicationIT`), 2 in order-fulfillment (`OutboxToKafkaFlowIT`, `OrderFulfillmentServiceApplicationIT`), 2 in support-notification (`OutboxToDeliveryFlowIT`, `SupportNotificationServiceApplicationIT`). All passed.

Integration test classes **not executed** by `verify`: `CatalogSearchServiceApplicationIT`, `InventoryRefurbServiceApplicationIT`, `OperationsServiceApplicationIT`, `PaymentServiceApplicationIT`, `PricingCheckoutServiceApplicationIT`, `ReportingServiceApplicationIT`, plus `CheckoutFlowIntegrationTest` (name matches no test include). This is a test configuration gap, not a build failure.

Build log: `logs/audit-mvn-verify.log` (gitignored).

### Docker image build

Command:

```bash
docker build -f services/revocart-identity-service/Dockerfile -t revocart-identity-service:audit .
```

Result: **success**, exit code 0, about 90 s. Image `revocart-identity-service:audit`, 709 MB. Verified inside the image: Java 25.0.5.1 (Temurin JRE), entrypoint `java -jar /app/app.jar`, working directory `/app`, exposed port 8081, user root (no `USER`). Build log: `logs/audit-docker-build-identity.log` (gitignored).

The other 10 images were **not built** during this audit. Their Dockerfiles are identical except module path and port, but this is inspection, not build proof.

### Not verified

- No application container was started (per requirement "Do not start all application services yet"). Therefore runtime behavior of the built image (startup, Flyway on the real DBs, health HTTP 200, Eureka registration, gateway routing, Kafka flows) was not tested.
- Infrastructure containers were not rebuilt or restarted.

---

## 13. Identified Issues and Risks

Severity scale: Critical / High / Medium / Low.

### ISSUE-01 — Kafka advertises `localhost:9092` — **Critical**

- Affected: `docker/docker-compose.yml` (`kafka` service), and containerized `revocart-identity-service`, `revocart-order-fulfillment-service`, `revocart-operations-service`, `revocart-support-notification-service`.
- Reason: `KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092` (confirmed in Compose file, container env and `/opt/kafka/config/server.properties`).
- Impact: container Kafka clients get metadata that points to their own `localhost`. Outbox relays, staff-offboarded consumer and notification consumer fail. Kafka flows cannot work across containers.
- Recommended solution: add an internal listener advertised as `kafka:29092` and keep the external listener `localhost:9092` (or `kafka:9092` plus `localhost:29092`). Recreate the Kafka container (volume kept). Set `KAFKA_BOOTSTRAP_SERVERS=kafka:29092` for app containers. Approval needed before editing Compose.

### ISSUE-02 — No application Compose file or container environment wiring — **Critical**

- Affected: repository (`docker/` has only `docker-compose.yml` for infrastructure); all 11 applications.
- Reason: all apps default to `localhost` (DB host/port 5432, Redis, Kafka, MinIO, Eureka, internal URLs, JWK URI). `.env` has host-only values (`POSTGRES_PORT=5433`, `*_HOST=localhost`). No file defines builds, networks, env vars, healthchecks or limits for apps.
- Impact: containers started from the Dockerfiles with defaults cannot connect to PostgreSQL/Redis/MinIO/Kafka/Eureka or call other services. The stack cannot be deployed as a unit.
- Recommended solution: add a new file (for example `docker/docker-compose.apps.yml`) with build contexts (root), `revocart-local-infra_revocart-net` as external network, per-service env values from section 6.4, `depends_on` with health conditions, `mem_limit`, and only gateway 8080 published. Approval needed before adding.

### ISSUE-03 — `.env` is tracked in Git and holds secrets — **Critical** (security)

- Affected: `.env` (tracked: `git ls-files .env` lists it), `.gitignore` (`.env` is commented out), `.dockerignore` (does not exclude `.env`).
- Reason: `.gitignore` has `#.env`; `.env` contains `REVOCART_JWT_PRIVATE_KEY_PEM`, `REVOCART_JWT_PUBLIC_KEY_PEM`, `POSTGRES_PASSWORD`, `REVOCART_BOOTSTRAP_ADMIN_PASSWORD`.
- Impact: anyone with repository access has the local signing key and passwords. The keys are local-development keys, but the practice is unsafe and the JWT private key can be misused if reused elsewhere. Classic Docker builds would send `.env` to the daemon in the context.
- Recommended solution: add `.env` and `.local-keys/` to `.gitignore` and `.dockerignore`; remove `.env` from Git tracking (`git rm --cached .env`); rotate local JWT keys and passwords if this repository is shared; add `.env` to `.dockerignore`. Not changed by this audit.

### ISSUE-04 — Multi-line JWT PEM values cannot be passed with `--env-file` — **High**

- Affected: `.env`, `services/revocart-identity-service`, `services/revocart-identity-service/src/main/java/com/revocart/identity/security/JwtTokenProvider.java`.
- Reason: `REVOCART_JWT_PRIVATE_KEY_PEM` and `REVOCART_JWT_PUBLIC_KEY_PEM` are unquoted multi-line values (base64 lines without PEM headers). Docker `--env-file` does not accept unquoted multi-line values; Compose `env_file` follows dotenv rules and would reject or misread this format.
- Impact: identity container starts with empty keys and generates an ephemeral RSA key pair (warning in log). Access tokens become invalid after each restart, and the JWK set changes. If a production/staging profile is used, startup fails (`require-configured-keys`).
- Recommended solution: pass keys as single-line base64 without headers (the parser strips headers and whitespace, so this works), or use a Compose `environment:` entry with a quoted value, or mount a secrets file. Adjust `.env.example`/runtime docs accordingly if approved.

### ISSUE-05 — Default profile is `local` only for identity — **High**

- Affected: eureka, gateway, catalog-search, inventory-refurb, pricing-checkout, order-fulfillment, payment, operations, support-notification, reporting `application.yml`.
- Reason: only `services/revocart-identity-service/src/main/resources/application.yml` has `spring.profiles.default: local`. Eureka client settings are only in `application-local.yml` for the other apps.
- Impact: containers started with default settings try Eureka at `http://localhost:8761/eureka/` inside their own container; registration and `lb://` routing fail.
- Recommended solution: set `SPRING_PROFILES_ACTIVE=local` for every container in the app Compose file (simplest, no code change), or set `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE=http://eureka:8761/eureka/` directly. Optionally add a default profile/container profile to the configs later, with approval.

### ISSUE-06 — Hard-coded `localhost` defaults for internal service URLs and JWK — **High**

- Affected: all 9 services and gateway (`revocart.services.*`, `revocart.security.jwt.jwk-set-uri` in `application.yml` and Java `@Value` defaults).
- Reason: defaults are `http://localhost:<port>` and `http://localhost:8081/api/v1/auth/.well-known/jwks.json`.
- Impact: inside containers, JWT validation (JWKS fetch), reporting aggregation, checkout/order/payment/operations internal calls fail unless each variable is overridden.
- Recommended solution: set the `REVOCART_*_URL` and `REVOCART_JWT_PUBLIC_KEY_JWK_URI` env vars per service in the app Compose file using container names (section 6.4). No code change needed.

### ISSUE-07 — Infrastructure ports published on all interfaces — **High** (security)

- Affected: `docker/docker-compose.yml` (all 5 services).
- Reason: port mappings without host IP bind to `0.0.0.0`.
- Impact: PostgreSQL, Redis, Kafka, MinIO and Elasticsearch are reachable from other hosts if the Windows firewall allows it; violates the local-only safety requirement.
- Recommended solution: bind to loopback, for example `"127.0.0.1:5433:5432"`, `"127.0.0.1:9000:9000"`, etc., in a later approved Compose change. Not changed now.

### ISSUE-08 — Container images run as root — **Medium** (security)

- Affected: all 11 Dockerfiles (runtime stage).
- Reason: no `USER` instruction; verified `revocart-identity-service:audit` runs as root.
- Impact: a process compromise gives root inside the container; larger blast radius.
- Recommended solution: create a non-root user in the runtime stage (for example `RUN useradd -r -u 1001 app && chown -R app:app /app` and `USER app`; use a `-jre` base image or `useradd` available in UBI/Temurin). Also set `read_only: true` with a writable tmp/uploads mount where possible.

### ISSUE-09 — No JVM memory limits or container limits — **Medium**

- Affected: all 11 Dockerfiles and any future Compose file.
- Reason: no `JAVA_TOOL_OPTIONS`/`-Xmx`, no `mem_limit` or `deploy.resources`.
- Impact: 11 JVMs on a 6.45 GiB Docker VM (already 2.2 GiB used by infrastructure) will likely exhaust memory or cause swapping if started without tuning.
- Recommended solution: set `JAVA_TOOL_OPTIONS=-Xms128m -Xmx256m` (per-service sizes in section 11) and `mem_limit` in the app Compose file. No Dockerfile change strictly needed.

### ISSUE-10 — No `HEALTHCHECK` in Dockerfiles and no app Compose health gating — **Medium**

- Affected: all 11 Dockerfiles (and missing app Compose).
- Reason: images define no healthcheck; startup ordering must be enforced externally.
- Impact: starting all containers at once produces DNS/connection warnings against Eureka and dependencies; orchestrators cannot tell when a service is ready.
- Recommended solution: add Compose healthchecks using `curl`/`wget` on `http://127.0.0.1:<port>/actuator/health` (note: `eclipse-temurin` images may lack `curl`; use a JRE base with `curl`, or add a health probe via Compose `wget`? Check tool availability before choosing) and `depends_on: condition: service_healthy`. All apps expose `/actuator/health` with probes enabled.

### ISSUE-11 — `.dockerignore` does not exclude `.env`, `.local-keys`, frontend or logs — **Medium**

- Affected: `.dockerignore`.
- Reason: only `target` and `.git` are listed; `REVOCART-FRONTEND/node_modules`, `logs/`, `docs/`, `.idea/`, `.env`, `.local-keys/` are not excluded.
- Impact: with classic builder, the whole repo (including secrets) is sent to the Docker daemon; slower builds and secret exposure risk. With BuildKit, only needed files were sent (2.96 MB observed), so current builds work.
- Recommended solution: add `.env*`, `.local-keys`, `logs`, `docs`, `REVOCART-FRONTEND`, `.idea`, `.github`, `.freebuff`, `.cloud-attachments`, `*.md`, `scripts` to `.dockerignore`. Approval needed before editing.

### ISSUE-12 — Each image re-downloads all Maven dependencies; build context copies all services — **Medium** (build time)

- Affected: all 11 Dockerfiles.
- Reason: each build stage runs `mvn` with a fresh local repository; all `services` are copied; no cache mount; `-DskipTests` still compiles test sources.
- Impact: 11 image builds repeat dependency download and compilation. The identity build Maven layer took ~72 s with warm network; 11 builds are heavy on a 4-CPU VM. Disk: about 7–8 GB for 11 images.
- Recommended solution: use `RUN --mount=type=cache,target=/root/.m2 mvn ...` (BuildKit), add `-Dmaven.test.skip=true` if test compilation is not needed for runtime images, and/or a shared base/build stage pattern. Optional; not a deployment blocker.

### ISSUE-13 — Operations uploads use container-local filesystem by default — **Medium**

- Affected: `services/revocart-operations-service/src/main/resources/application.yml` (`revocart.storage.type: local`, `local-upload-dir: ./data/uploads/acquisition`), and the operations Dockerfile.
- Reason: default storage type is `local` and the container has no volume for `/app/data`.
- Impact: uploaded acquisition media is lost when the container is recreated; not shared across replicas.
- Recommended solution: either set `REVOCART_STORAGE_TYPE=s3` with `MINIO_*` env (MinIO is available) or add a named volume mounted at the upload directory and set `REVOCART_UPLOAD_DIR` to that path.

### ISSUE-14 — App DB user default differs from actual PostgreSQL user — **Low/Medium**

- Affected: all 9 service `application.yml` files (`${POSTGRES_USER:revocart}`); running Postgres role is `postgres`.
- Reason: local `.env` overrides the user to `postgres`, so host runs work. Containers without the variable would use `revocart`.
- Impact: authentication failure and health DOWN if `POSTGRES_USER` is not provided in the container env.
- Recommended solution: include `POSTGRES_USER=postgres` in the app Compose env (no config change needed for local Docker).

### ISSUE-15 — Six `*ApplicationIT` classes and `CheckoutFlowIntegrationTest` never run in `verify` — **Low** (test coverage)

- Affected: catalog-search, inventory-refurb, operations, payment, pricing-checkout, reporting POMs.
- Reason: Failsafe plugin is not declared in those POMs; test class names do not match Surefire includes.
- Impact: module-level integration coverage is not part of the build; failures in those ITs would be missed.
- Recommended solution: declare `maven-failsafe-plugin` in those modules (same as identity) and rename `CheckoutFlowIntegrationTest` to `*IT` if it should run at verify. Separate from Docker readiness.

### ISSUE-16 — Elasticsearch is unused but still running and configured in `.env` — **Low** (resources)

- Affected: `docker/docker-compose.yml` (`elasticsearch`), `.env` (`ELASTICSEARCH_URIS`).
- Reason: no service dependency or config uses Elasticsearch now; it consumes about 1.03 GiB of the 6.45 GiB Docker VM.
- Impact: wastes memory that the 11 app containers need on a 16 GB laptop.
- Recommended solution: stop Elasticsearch for app-stack runs (keep the volume); optionally remove it from local Compose in a later approved change.

### ISSUE-17 — Gateway Swagger URLs are browser `localhost` links; `.github/workflows/ci.txt` is not active — **Low**

- Affected: `infrastructure/revocart-gateway/src/main/resources/application-local.yml` (Swagger UI URLs `http://localhost:8081..8090/v3/api-docs`); `.github/workflows/ci.txt`.
- Reason: Swagger URLs are UI links only and work when the browser is on the same machine with service ports reachable; CI file uses `.txt` so GitHub Actions ignores it.
- Impact: Swagger "try it" across services does not work in a pure-container setup where only 8080 is published; no CI runs.
- Recommended solution: proxy Swagger docs through gateway routes if needed; rename CI file to `.yml` when CI is configured. Neither is a deployment blocker.

---

## 14. Recommended Corrections

None of these changes were applied. Each needs approval before editing.

| # | Priority | Correction | Files to change |
| --- | --- | --- | --- |
| 1 | Blocker | Add internal/external Kafka listeners (`INTERNAL://kafka:29092`, `EXTERNAL://localhost:9092`) and recreate Kafka container (volume kept). | `docker/docker-compose.yml` |
| 2 | Blocker | Add `docker/docker-compose.apps.yml` (new file): 11 services with root build context and per-service Dockerfile; network `revocart-local-infra_revocart-net` as external; per-service env from section 6.4; `SPRING_PROFILES_ACTIVE=local`; only gateway port 8080 published (`127.0.0.1:8080:8080`); healthchecks + `depends_on` conditions; `mem_limit` and `JAVA_TOOL_OPTIONS`; volume or MinIO mode for operations uploads. | New file, no existing files changed |
| 3 | Blocker for secrets | Stop tracking `.env`; add `.env` and `.local-keys/` to `.gitignore` and `.dockerignore`; rotate local keys/passwords if the repo is shared. | `.gitignore`, `.dockerignore`, Git index |
| 4 | High | Provide JWT PEM keys in a container-safe form (single-line base64, quoted env value, or secret mount). | `.env` format / Compose env / docs |
| 5 | High | Bind infrastructure host ports to `127.0.0.1` only. | `docker/docker-compose.yml` |
| 6 | Medium | Add non-root `USER` to all 11 Dockerfiles; add Compose `HEALTHCHECK`/healthchecks; set JVM memory options. | 11 Dockerfiles, app Compose |
| 7 | Medium | Exclude `.env*`, `.local-keys`, `REVOCART-FRONTEND`, `logs`, `docs`, IDE/tool folders from `.dockerignore`; add Maven cache mount in build stages. | `.dockerignore`, 11 Dockerfiles |
| 8 | Low | Stop Elasticsearch during app-stack runs; consider removing unused ES config from `.env`. | Operational step / `.env` |
| 9 | Low | Declare Failsafe in the 6 modules that lack it; rename `CheckoutFlowIntegrationTest` if it should run in `verify`; rename `ci.txt` to `ci.yml` when CI is ready. | Module POMs, test file, `.github/workflows/` |

---

## 15. Final Deployment Readiness Status

**Status: NOT READY**

Summary of the readiness gates:

| Gate | Result |
| --- | --- |
| Maven build of all modules | **PASS** — `./mvnw clean verify`, 13/13 modules, 276 tests, 0 failures |
| All 11 Dockerfiles present and internally consistent | **PASS** (inspection); one image built successfully |
| Docker images can be built on this laptop | **Verified for 1 of 11** (`revocart-identity-service`, 709 MB, exit 0); other 10 identical by inspection, not built |
| Infrastructure reachable from containers on shared network | **PASS** for DNS/network reuse (`postgres`, `kafka`, `redis`, `minio`, `elasticsearch` resolve on `revocart-local-infra_revocart-net`) |
| Kafka usable from application containers | **FAIL** — advertises `localhost:9092` |
| Application containers have correct runtime config | **FAIL** — no app Compose/env wiring; 10 of 11 apps lack default `local` profile; host-oriented `.env` not usable unchanged; multi-line JWT PEM not compatible with `--env-file` |
| Container security and resource limits | **FAIL/partial** — root user, no memory limits, infrastructure ports on `0.0.0.0` |
| Runtime verification of app containers | **NOT TESTED** — containers were not started, per requirements |

What must happen to move to **READY WITH MINOR ISSUES**:

1. Apply correction 1 (Kafka listeners) and correction 2 (app Compose + env wiring). 
2. Re-run image builds for all 11 apps and start them with the corrected Compose, then check `/actuator/health` for each.

To reach **READY** (local Docker deployment): also apply corrections 3–7 (secrets hygiene, non-root users, loopback port binding, memory limits, healthchecks) and document the container run commands.

### Safety confirmations for this audit

- **Files modified:** only this report (`REVOCART_DOCKER_DEPLOYMENT_READINESS_REPORT.md`) was created. No source, POM, Dockerfile, Compose, `.env` or secrets were edited. Build output under `target/` was regenerated by `./mvnw clean verify` (gitignored). Two gitignored logs were created: `logs/audit-mvn-verify.log` and `logs/audit-docker-build-identity.log`.
- **Docker artifacts created:** one local image `revocart-identity-service:audit` (709 MB). Remove with `docker image rm revocart-identity-service:audit` if not needed. One temporary `alpine:3.20` test container for DNS checks was removed by `--rm`.
- **Existing infrastructure:** `revocart-postgres`, `revocart-redis`, `revocart-kafka`, `revocart-minio`, `revocart-elasticsearch` were not restarted, rebuilt or stopped. No volumes, containers or databases were deleted or reset. No `docker compose down`, `down -v`, `git reset`, `checkout`, `clean` or similar destructive command was used. Git working tree was clean before and no tracked files were changed.
- **Not verified:** runtime startup of application containers, Flyway against the real service databases, Eureka registration from containers, gateway routing from a container, Kafka flows from containers, memory use of the 11 app containers. These require the corrections above and explicit approval to start services.
