# RevoCart Backend (`revocart-backend`)

**Status:** Initial Project Scaffolding — Ready for Service-by-Service Implementation  
**Baseline Stack:** Java 25 (LTS) · Spring Boot 4.1.3 · Spring Cloud 2025.1.5 (*Oakwood*) · Springdoc OpenAPI 3.2.0 · PostgreSQL · Flyway · Apache Kafka · Redis · Elasticsearch · MinIO (Local S3)

---

## 1. Architecture Alignment & 10-Module Mapping

This Maven multi-module repository implements the approved **10-module RevoCart architecture** documented under `docs/architecture/` and `docs/modules/`.

### Infrastructure Applications (`infrastructure/`)

| Application | Port | Responsibility |
|---|---:|---|
| `revocart-eureka` | `8761` | Local-only Spring Cloud Netflix Eureka Service Discovery registry |
| `revocart-gateway` | `8080` | Spring Cloud Gateway (WebFlux) edge router using `lb://` discovery & JWT security foundation |

### 10 Business Services (`services/`)

| Module | Artifact & `spring.application.name` | Port | PostgreSQL Database | Prompt Name Mapping |
|---|---|---:|---|---|
| **M01** | `revocart-identity-service` | `8081` | `revocart_identity` | `revocart-identity-service` |
| **M02** | `revocart-partner-procurement-service` | `8082` | `revocart_partner_procurement` | `revocart-partner-service` (+ Procurement #4) |
| **M03** | `revocart-catalog-search-service` | `8083` | `revocart_catalog_search` | `revocart-catalog-service` (+ Search #17) |
| **M04** | `revocart-inventory-refurb-service` | `8084` | `revocart_inventory_refurb` | `revocart-supply-service` (Inventory #5 + Refurb #6) |
| **M05** | `revocart-pricing-checkout-service` | `8085` | `revocart_pricing_checkout` | `revocart-buying-service` (Pricing #7 + Cart/Checkout #8) |
| **M06** | `revocart-order-fulfillment-service` | `8086` | `revocart_order_fulfillment` | `revocart-order-service` (Orders #9 + Fulfillment #11) |
| **M07** | `revocart-payment-service` | `8087` | `revocart_payments` | Payment #10 (standalone financial boundary) |
| **M08** | `revocart-operations-service` | `8088` | `revocart_operations` | `revocart-repair-service` + `revocart-store-service` + Workforce #14 |
| **M09** | `revocart-support-notification-service` | `8089` | `revocart_support_notification` | `revocart-engagement-service` (Support #15 + Notification #16) |
| **M10** | `revocart-reporting-service` | `8090` | `revocart_reporting` | `revocart-admin-service` (Reporting & Analytics #18) |

---

## 2. Prerequisites

- **JDK 25** (e.g., Eclipse Temurin 25 LTS) configured via `JAVA_HOME`
- **Docker & Docker Compose** (for local PostgreSQL, Kafka, Redis, MinIO, Elasticsearch, and Testcontainers)

---

## 3. Local Setup & Run Instructions

### 3.1 Configure Local Environment

```powershell
Copy-Item .env.example .env
```

### 3.2 Start Local Infrastructure (Docker Compose)

```powershell
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/docker-compose.yml ps
```

Stop infrastructure:

```powershell
docker compose -f docker/docker-compose.yml down
```

*(Add `-v` only if you want to wipe local volumes.)*

### 3.3 Build & Verify All Modules

```powershell
.\mvnw.cmd clean verify
```

On Linux/macOS:

```bash
./mvnw clean verify
```

### 3.4 Recommended Local Startup Sequence

1. Start Docker Compose dependencies (`postgres`, `kafka`, `redis`, `minio`, `elasticsearch`).
2. Start **`revocart-eureka`** with profile `local` (`http://localhost:8761`).
3. Start required business services (`services/revocart-*`) with `--spring.profiles.active=local` and verify registration in the Eureka dashboard.
4. Start **`revocart-gateway`** with `--spring.profiles.active=local` (`http://localhost:8080`).
5. Route API traffic through `http://localhost:8080`.

---

## 4. Architecture & Governance Rules

- Public roles are strictly `ADMIN`, `BUYER`, and `PARTNER`.
- Customer-facing sellable product types are `NEW` and `REFURBISHED`; `USED` is an internal intake condition only.
- Each service owns its own PostgreSQL database and Flyway migrations (`src/main/resources/db/migration`). Zero cross-service foreign keys.
- Never commit `.env`, credentials, or private keys.
