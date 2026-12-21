# Run RevoCart Backend in IntelliJ IDEA

This guide shows how to import, configure, and run the RevoCart backend in IntelliJ IDEA on Windows. It assumes the repository is already cloned at `D:\Office Projects\revocart`.

## 1. Prerequisites

- **IntelliJ IDEA** (Ultimate recommended; Community works for Spring Boot run configs).
- **JDK 25** installed. This machine has:
  - `C:\Program Files\Java\jdk-25.0.5.0.3`
  - `C:\Users\<you>\.jdks\temurin-25`
  Use either; the project's language level is JDK 25.
- **Docker Desktop** running (for PostgreSQL, Kafka, Redis, MinIO, Elasticsearch).
- **Git** (optional, for generating JWT keys with OpenSSL).
- **OpenSSL** (bundled with Git for Windows).

## 2. Import the project

1. Open IntelliJ IDEA.
2. Choose **File > Open**.
3. Select the folder `D:\Office Projects\revocart` (the one containing the root `pom.xml`).
4. IntelliJ detects the Maven multi-module project. Click **Load Maven Project** when prompted.
5. Wait for Maven import to finish. IntelliJ creates a module for the root POM plus one module per entry in `<modules>`.

If modules are missing, right-click the root `pom.xml` and choose **Maven > Reload Project**.

Before opening or building any service module, install the shared library once:

- Windows: `install-common.cmd`
- Git Bash: `./install-common.sh`

This runs `mvnw -q -pl infrastructure/revocart-common install -DskipTests` with JDK 25 and makes `com.revocart.common.error` resolve reliably.

## 2.5 Fresh clone setup (run once)

1. Set `JAVA_HOME` to JDK 25.
2. Run the one-command setup: `install-common.cmd` (Windows) or `./install-common.sh` (Git Bash).
3. Open IntelliJ and choose **File > Open**, then select the folder that contains the root `pom.xml`.
4. When IntelliJ asks, click **Load Maven Project**.
5. Wait until the Maven import finishes and all 13 modules appear.
6. If any module is missing, right-click the root `pom.xml` and choose **Maven > Reload Project**.
7. Run **Build > Rebuild Project** (Ctrl+Shift+F9) to compile every module from source.
8. Confirm the Project SDK and the Maven runner JRE are both JDK 25 (Settings > Build, Execution, Deployment > Build Tools > Maven > Runner).

Do not open a single service folder directly; always open the repository root so `revocart-common` resolves as a module.

## 3. Configure the JDK

1. Open **File > Project Structure** (Ctrl+Alt+Shift+S).
2. Under **Project**, set:
   - **SDK**: JDK 25 (add it via **Add SDK > JDK** pointing to `C:\Program Files\Java\jdk-25.0.5.0.3` or `C:\Users\<you>\.jdks\temurin-25`).
   - **Language level**: 25.
3. Under **Modules**, confirm each module uses the Project SDK.
4. The repository already ships `.idea/misc.xml` with `project-jdk-name="25"` and `languageLevel="JDK_25"`. If IntelliJ complains about a missing SDK named "25", either rename your JDK to "25" in **Project Structure > SDKs** or edit `.idea/misc.xml`.

## 4. Start infrastructure

From a terminal (Git Bash or PowerShell) in the project root:

```bash
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/docker-compose.yml ps
```

This starts PostgreSQL on port 5433, Kafka on 9092, Redis on 6379, MinIO on 9000/9001, and Elasticsearch on 9200. The init script creates all nine service databases.

## 5. Prepare environment variables

IntelliJ does not load `.env` automatically. You have two options.

### Option A: EnvFile plugin (recommended)

1. Install the **EnvFile** plugin (Settings > Plugins).
2. Copy `.env.example` to `.env` and fill in values.
3. In each run configuration, enable **EnvFile** and point it at `.env`.

### Option B: Put variables in the run configuration

Add variables in **Run > Edit Configurations > Environment variables**.

Minimum variables for local run:

```
POSTGRES_HOST=localhost
POSTGRES_PORT=5433
POSTGRES_USER=postgres
POSTGRES_PASSWORD=postgres
KAFKA_BOOTSTRAP_SERVERS=localhost:9092
REDIS_HOST=localhost
REDIS_PORT=6379
EUREKA_SERVER_URL=http://localhost:8761/eureka/
REVOCART_INTERNAL_TOKEN=revocart-local-internal-token
REVOCART_OTP_EXPOSE_CODE=true
```

### JWT keys (identity service only)

The identity service needs an RSA key pair. Generate one if missing:

```powershell
if (!(Test-Path .local-keys)) { New-Item -ItemType Directory -Path .local-keys | Out-Null }
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out .local-keys\jwt-private.pem
openssl pkey -in .local-keys\jwt-private.pem -pubout -out .local-keys\jwt-public.pem
```

Then set, in the identity run configuration only:

```
REVOCART_JWT_PRIVATE_KEY_PEM=<contents of .local-keys/jwt-private.pem>
REVOCART_JWT_PUBLIC_KEY_PEM=<contents of .local-keys/jwt-public.pem>
REVOCART_JWT_KEY_ID=revocart-identity-key-1
```

Paste the full PEM text (including `-----BEGIN...-----` lines) as the value. See `docs/development/JWT-KEY-MANAGEMENT.md` for details.

## 6. One-time admin bootstrap

There is no seeded admin account. Run identity once with the bootstrap flag; the process exits after the attempt. The bootstrap runs only when you pass `--bootstrap-admin`.

### 6.1 Create the bootstrap run configuration

1. Open the project in IntelliJ and wait for Maven import to finish.
2. In the Project tool window, open `services/revocart-identity-service/src/main/java/com/revocart/identity/IdentityServiceApplication.java`.
3. Right-click the `main` method (or the class) and choose **Run 'IdentityServiceApplication.main()'** (or **Debug**). IntelliJ creates a Spring Boot run configuration.
4. Open **Run > Edit Configurations...**.
5. In the left list, select the new `IdentityServiceApplication` configuration.
6. Set **Active profiles** to `local`.
7. In **Program arguments**, paste:

```
--bootstrap-admin --server.port=0
```

8. In **Environment variables**, click the folder icon and add these three variables (use **+** for each):

```
REVOCART_BOOTSTRAP_ADMIN_EMAIL=admin@revocart.local
REVOCART_BOOTSTRAP_ADMIN_PASSWORD=ChangeMe-Admin-123!
REVOCART_BOOTSTRAP_ADMIN_FULL_NAME=RevoCart Admin
```

Also keep the normal variables from section 5 (POSTGRES_*, KAFKA_*, REDIS_*, EUREKA_*, REVOCART_INTERNAL_TOKEN, and the JWT variables for identity).
9. Set **JRE** to the Project SDK (JDK 25).
10. Set **Working directory** to the module or project root.
11. Click **Apply**, then **OK**.
12. Click the green Run button (or Shift+F10) for that configuration.

The service starts, creates the admin account, and exits. Watch the Run tool window for a success message or an error.

If you prefer, you can also run it from the terminal instead of IntelliJ:

```bash
./mvnw.cmd -pl services/revocart-identity-service spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--bootstrap-admin --server.port=0"
```

Set the same environment variables in your shell before running it.

Run it once. The service creates the admin account and exits.

### 6.2 Sign in as admin

After bootstrap, log in through the gateway:

```
POST http://localhost:8080/api/v1/auth/login
Content-Type: application/json

{ "identifier": "admin@revocart.local", "password": "ChangeMe-Admin-123!" }
```

Use the returned access token as `Authorization: Bearer <token>` for admin endpoints.

### 6.3 Clean up

Remove the three `REVOCART_BOOTSTRAP_ADMIN_*` variables for normal runs. Do not commit the password; keep it in your local shell or `.env`. If an admin already exists, the bootstrap attempt may fail or report a conflict.

## 7. Start order

Start services in this order. Each is a Spring Boot application main class.

| # | Module | Main class | Port | Profile |
|---|---|---|---:|---|
| 1 | `revocart-eureka` | `com.revocart.eureka.EurekaServerApplication` | 8761 | local |
| 2 | `revocart-identity-service` | `com.revocart.identity.IdentityServiceApplication` | 8081 | local |
| 3 | `revocart-catalog-search-service` | `com.revocart.catalogsearch.CatalogSearchServiceApplication` | 8083 | local |
| 4 | `revocart-inventory-refurb-service` | `com.revocart.inventoryrefurb.InventoryRefurbServiceApplication` | 8084 | local |
| 5 | `revocart-pricing-checkout-service` | `com.revocart.pricingcheckout.PricingCheckoutServiceApplication` | 8085 | local |
| 6 | `revocart-order-fulfillment-service` | `com.revocart.orderfulfillment.OrderFulfillmentServiceApplication` | 8086 | local |
| 7 | `revocart-payment-service` | `com.revocart.payment.PaymentServiceApplication` | 8087 | local |
| 8 | `revocart-operations-service` | `com.revocart.operations.OperationsServiceApplication` | 8088 | local |
| 9 | `revocart-support-notification-service` | `com.revocart.supportnotification.SupportNotificationServiceApplication` | 8089 | local |
| 10 | `revocart-reporting-service` | `com.revocart.reporting.ReportingServiceApplication` | 8090 | local |
| 11 | `revocart-gateway` | `com.revocart.gateway.GatewayApplication` | 8080 | local |

Notes:

- Only `revocart-identity-service` has `spring.profiles.default: local`. All other services require you to set the active profile to `local` in IntelliJ (Run config > Active profiles = `local`, or Program arguments = `--spring.profiles.active=local`). Otherwise the `default` profile is used and `application-local.yml` is not loaded.
- With the `local` profile active, `application-local.yml` reads `POSTGRES_PASSWORD` (default `revocart_local_change_me`). The Docker Compose Postgres uses password `postgres`, so set `POSTGRES_PASSWORD=postgres` in the run config environment variables.
- Start Eureka first and wait until `http://localhost:8761` responds.
- Start the gateway last, after services register.

## 8. Create run configurations

For each service:

1. Right-click its `*Application.java` main class and choose **Run '<Name>.main()'** (or **Debug**). IntelliJ creates a Spring Boot run configuration automatically.
2. Open **Run > Edit Configurations**, select the new config.
3. Set:
   - **Active profiles**: `local`
   - **Environment variables**: the variables from section 5.
   - **JRE**: Project SDK (JDK 25).
   - **Working directory**: the module directory is fine; the root also works.
4. For identity, also add the JWT variables.
5. Optionally enable the **EnvFile** plugin entry.

### Compound configuration (run many at once)

1. In **Run > Edit Configurations**, click **+** and choose **Compound**.
2. Add the 11 run configurations in start order.
3. Run the compound configuration to start everything.

IntelliJ starts them in parallel by default. If you need strict ordering, start them manually one by one.

## 9. Useful URLs

- Eureka dashboard: `http://localhost:8761`
- Gateway: `http://localhost:8080`
- Swagger UI (via gateway): `http://localhost:8080/swagger-ui.html`
- Service health (example identity): `http://localhost:8081/actuator/health`
- JWKS: `http://localhost:8081/api/v1/auth/.well-known/jwks.json`

## 10. Build and tests in IntelliJ

- Set IntelliJ's Maven runner JDK to JDK 25: **Settings > Build, Execution, Deployment > Build Tools > Maven > Runner > JRE** = Project SDK (JDK 25). Otherwise Maven uses JDK 21 and fails with `release version 25 not supported`, and `revocart-common` classes (including `ApiException`) may resolve to a stale or incompatible version.

- **Build project**: `Build > Build Project` (Ctrl+F9). Maven must be imported first.
- **Run tests**: right-click a test class or method and choose **Run**. IntelliJ uses JUnit 5.
- **Run all tests for a module**: right-click the module's `src/test` folder.
- **Maven goals**: open the **Maven** tool window and run `verify`, `test`, or `clean install` on the root or a module.
- Integration tests (`*IT.java`) are excluded from Surefire and run via Failsafe during `verify`. They need Docker running.

## 11. Troubleshooting

- **Port already in use**: another service or a previous run is still running. Stop it or change `server.port`.
- **Database connection refused**: PostgreSQL container not running or wrong host/port. Check `docker compose ps` and `POSTGRES_*` variables.
- **SCRAM-based authentication, but no password was provided**: the `local` profile is not active or `POSTGRES_PASSWORD` is empty. Set Active profiles to `local` and `POSTGRES_PASSWORD=postgres` (or your Postgres password).
- **Flyway migration errors**: do not edit applied migrations. Resetting the database volume (`docker compose down -v`) is destructive; use only if you accept data loss.
- **Ephemeral JWT key warning** (`No JWT key pair configured... generating an ephemeral RSA key`): set `REVOCART_JWT_PRIVATE_KEY_PEM` and `REVOCART_JWT_PUBLIC_KEY_PEM` in the identity run config.
- **Service not in Eureka**: check `EUREKA_SERVER_URL` and that Eureka is running. Services retry registration.
- **Kafka consumer errors**: ensure Kafka container is healthy and `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`.
- **Tests fail with Testcontainers**: Docker must be running and accessible. Increase Docker memory if needed.
- **`ApiException cannot be converted to Throwable` / `getMessage()` not found**: `revocart-common` was built with the wrong JDK or a stale jar is in the local Maven repo. Set JAVA_HOME and the IntelliJ Maven runner to JDK 25, then run `mvn -q -pl infrastructure/revocart-common clean install -DskipTests` and reload the Maven project.
- **Reporting service startup failure**: historical issue; Phase C added a `RestClient.Builder` bean. If it still fails, check its logs.

## 12. Stop everything

Stop run configurations in IntelliJ, then:

```bash
docker compose -f docker/docker-compose.yml down
```

Use `down -v` only if you want to delete all data volumes.