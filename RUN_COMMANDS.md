# Run commands

Run these commands from the project root in Git Bash.
All builds need JDK 25.

In PowerShell or cmd, use the `.cmd` wrappers instead of the `.sh` files:

```powershell
.\run-service.cmd eureka
.\run-all-services.cmd
.\run-all-services.cmd status
.\run-all-services.cmd stop
```

The `.cmd` wrappers find Git Bash and run the `.sh` script.
Do not run `.sh` files directly in PowerShell; it cannot read the first `#!/usr/bin/env bash` line.

## Set JDK 25

```bash
export JAVA_HOME='C:\Users\jiten\.jdks\temurin-25'
```

## Start one service

```bash
./run-service.sh <service>
```

Examples:

```bash
./run-service.sh operations
./run-service.sh identity
./run-service.sh catalog-search
./run-service.sh gateway
./run-service.sh eureka
```

The script loads `.env`, installs `revocart-common`, compiles the service, then starts it with the `local` profile.

## Start all services

```bash
./run-all-services.sh
```

Starts eureka first, then the services, then gateway.
After each start, the script calls `http://127.0.0.1:<port>/actuator/health` until it gets HTTP 200, or until a timeout of 150 seconds.
Then the script starts the next service.
If health does not return 200 in time, the script stops that service, prints the last 20 log lines, and exits with code 1.
Logs go to `logs/run/<service>.log`.

## Health summary

At the end, the script prints a health summary table:

```
Health summary
SERVICE                  PORT   RESULT           HEALTH
pricing-checkout         8085   started          UP (HTTP 200)
```

| Column | Meaning |
| --- | --- |
| `SERVICE` | Service name. |
| `PORT` | Port from `application.yml`. |
| `RESULT` | `started`, `skipped` (port in use), `already running` (started by the script), or `failed`. |
| `HEALTH` | `UP (HTTP 200)`, `HTTP <code>` (not 200), or `no response`. |

Start only some services:

```bash
./run-all-services.sh eureka payment identity
```

Show status:

```bash
./run-all-services.sh status
```

The status table has four columns: `SERVICE`, `PORT`, `STATE` and `HEALTH`.
`STATE` shows `running (script, PID <n>)`, `port in use (maybe started elsewhere)` or `stopped`.
If the port is open, the script calls `/actuator/health` and shows `UP (HTTP 200)`, `HTTP <code>` or `no response` in `HEALTH`.
If the port is closed, `HEALTH` is `-`.

Stop services started by the script:

```bash
./run-all-services.sh stop
```

If a port is already in use (for example, a service started in IntelliJ), the script skips that service.
The health summary still shows the health result for the running service on that port.

## All service names

| Service name | Module folder | Port |
| --- | --- | --- |
| `eureka` | `infrastructure/revocart-eureka` | 8761 |
| `identity` | `services/revocart-identity-service` | 8081 |
| `catalog-search` | `services/revocart-catalog-search-service` | 8083 |
| `inventory-refurb` | `services/revocart-inventory-refurb-service` | 8084 |
| `pricing-checkout` | `services/revocart-pricing-checkout-service` | 8085 |
| `payment` | `services/revocart-payment-service` | 8087 |
| `order-fulfillment` | `services/revocart-order-fulfillment-service` | 8086 |
| `operations` | `services/revocart-operations-service` | 8088 |
| `reporting` | `services/revocart-reporting-service` | 8090 |
| `support-notification` | `services/revocart-support-notification-service` | 8089 |
| `gateway` | `infrastructure/revocart-gateway` | 8080 |

## Manual commands

Install `revocart-common`:

```bash
./mvnw -q -pl infrastructure/revocart-common install -DskipTests
```

Compile one service and its dependencies:

```bash
./mvnw -q -pl services/revocart-operations-service -am compile -DskipTests
```

Start one service with the `local` profile (after loading `.env`):

```bash
set -a; . ./.env; set +a
./mvnw -pl services/revocart-operations-service spring-boot:run -Dspring-boot.run.profiles=local
```

## Service ports

Each port is set in the service's `src/main/resources/application.yml` file.

## Tests (identity service)

Unit tests:

```bash
./mvnw -pl services/revocart-identity-service -am test
```

Integration tests (uses the running Postgres, Kafka and Redis in Docker):

```bash
./mvnw -pl services/revocart-identity-service -am verify -Dit.test='AdminLockoutIT,IdentitySecurityDefectIT,AuthRateLimitIT,IdentityAuthFlowIT'
```
