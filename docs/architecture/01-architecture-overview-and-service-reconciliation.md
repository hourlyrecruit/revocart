# 01 — Architecture Overview & Service Reconciliation

**Document Status:** Planned Baseline — Pending Architectural Review & Approval  
**Project Phase:** Planning → Technical Documentation → Architecture Review → Approval → Implementation  
**Source Specification:** `RevoCart_Backend_Architecture_Technical_Specification.md`  
**Implementation Status:** No backend code, microservices, Maven projects, or infrastructure have been created yet.

---

## 1. Purpose and Scope

This document establishes the central backend architecture overview for **RevoCart**, an electronics retail and services platform. It reconciles the **18 proposed microservice boundaries** defined in the baseline specification into a cohesive **10-business-module documentation and initial planning structure**, without prematurely creating 18 independent deployable services.

### 1.1 Business Model & Ownership Rules

All backend modules must enforce the following non-negotiable business rules from the architecture specification:

1. **RevoCart is the retailer and seller:** RevoCart sells `NEW` and `REFURBISHED` electronics directly to buyers (`BUYER`).
2. **Partners are suppliers, not marketplace sellers:** Approved partners (`PARTNER`) supply products or inventory to RevoCart. Partners do **not** transact directly with buyers, set buyer-facing retail prices, or own buyer orders/payments.
3. **Public application roles:** Strictly three public roles exist: `ADMIN`, `BUYER`, and `PARTNER`.
   - KYC status, account status, and partner approval are **business states**, not roles.
   - Technicians, customer-support agents, store operators, warehouse personnel, and refurbishment/quality staff are **internal RevoCart workforce job functions**, not public roles or partner accounts.
4. **Sellable vs. intake device conditions:**
   - Customer-facing sellable product types are strictly `NEW` and `REFURBISHED`.
   - `USED` is strictly a source/intake condition for a pre-owned device; it is **never** customer-facing or sellable until it passes the refurbishment and quality approval workflow.
5. **Segregated inventory workflows:** New inventory and refurbished inventory follow distinct receiving, validation, and quality workflows.

---

## 2. Technology Baseline & Compatibility Gate

### 2.1 Approved Baseline Stack

| Area | Selected Technology | Backend Role | Status |
|---|---|---|---|
| Language | Java 25 | All Spring Boot business services | Approved Baseline |
| Framework | Spring Boot | Microservice runtime & dependency injection | Approved Baseline |
| Security | Spring Security | Authentication integration & RBAC/PBAC | Approved Baseline |
| Persistence | Spring Data JPA / Hibernate | Repository & ORM layer | Approved Baseline |
| API Gateway | Spring Cloud Gateway | Public HTTPS routing & edge policies | Approved Baseline |
| API Style & Docs | REST (HTTPS/JSON) + OpenAPI / Swagger | Synchronous contracts & API docs | Approved Baseline |
| Messaging | Apache Kafka | Asynchronous domain events | Approved Baseline |
| Primary Database | PostgreSQL (Amazon RDS in AWS) | Service-owned transactional storage | Approved Baseline |
| Cache | Redis (Amazon ElastiCache in AWS) | Selected caching, rate-limiting & short-lived coordination | Approved Baseline |
| Search Engine | Elasticsearch | Derived product search index & filtering | Approved Baseline (Adoption timing `OPEN DECISION`) |
| Object Storage | Amazon S3 | Product media, inspection/repair files, documents | Approved Baseline |
| Schema Migrations | Flyway | Versioned per-service SQL migrations | Approved Baseline |
| Build & Packaging | Maven + Docker | Build toolchain & container packaging | Approved Baseline |
| CI/CD | GitHub Actions | Build, test, scan, ECR publish & deploy | Approved Baseline |
| Production Runtime | Amazon ECS with Fargate | Serverless container orchestration | Proposed Baseline |
| Local Discovery | Spring Cloud Netflix Eureka Server/Client + Spring Cloud LoadBalancer | Local `lb://` service resolution | Approved Local Baseline |
| Prod Discovery | AWS Cloud Map / ECS Service Discovery | Internal service discovery in AWS | Proposed Baseline |
| Observability | Spring Boot Actuator + Micrometer + OpenTelemetry + Amazon CloudWatch | Health, metrics, distributed tracing, logs & alarms | Approved Baseline |
| Secrets | AWS Secrets Manager | Credentials, keys, external provider secrets | Approved Baseline |

### 2.2 Excluded Technologies

- **MongoDB:** Explicitly excluded from the initial backend stack.
- **Kubernetes:** Explicitly excluded from the initial ECS/Fargate deployment baseline.
- **Extra databases/brokers:** Do not introduce additional databases, message brokers, or infrastructure tools without documented justification and approval.

### 2.3 Version Compatibility Gate (`OPEN DECISION`)

> [!IMPORTANT]
> **OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE:** Exact pinned versions for Java 25 toolchain, Spring Boot release line, Spring Cloud release train, Maven Wrapper, Flyway, Testcontainers, and OpenTelemetry BOM must be verified against the official Spring Boot / Spring Cloud Java 25 compatibility matrix and pinned before repository scaffolding begins.

---

## 3. Reconciliation: 10 Business Modules vs. 18 Proposed Services

The source specification defines **18 proposed business microservice boundaries** (Section 4.1) while explicitly noting: *"These are architecture boundaries, not proof that all services must be implemented in the first delivery phase."* To prevent premature fragmentation (18 empty repositories/deployments) while preserving strict domain boundaries, the backend architecture is organized into **10 planned business modules**.

### 3.1 Reconciliation Matrix

| Module ID | Business Module Name | Reconciled Proposed Services (from 18-Service Register) | Logical Cohesion Rationale | Target Delivery Phase |
|---|---|---|---|---|
| **M01** | Identity & Access Management | #1 Identity and Access Service | Foundational user identity, authentication, public roles (`ADMIN`, `BUYER`, `PARTNER`), staff identity linkage, and permission enforcement. | Phase 1 |
| **M02** | Partner & Procurement Management | #2 Partner Management Service<br>#4 Procurement Service | End-to-end B2B supply acquisition: partner onboarding/KYC/agreements/supply submissions feed directly into procurement RFQs, quotations, POs, and goods receiving. | Phase 1 (Partner) / Phase 2 (Procurement) |
| **M03** | Product Catalog & Search Discovery | #3 Product Catalog Service<br>#17 Search and Discovery Service | Catalog owns authoritative product definitions (`NEW`/`REFURBISHED`); Search builds the derived, rebuildable Elasticsearch index from Catalog and Inventory events. | Phase 1 (Catalog) / Phase 2 (Search) |
| **M04** | Inventory & Refurbishment Quality | #5 Inventory Service<br>#6 Refurbishment and Quality Service | Intake of `USED` devices, inspection, refurbishment, grading, and quality approval directly gate `REFURBISHED` stock becoming `SELLABLE` in Inventory. | Phase 1 (Inventory) / Phase 2 (Refurbishment) |
| **M05** | Pricing, Promotions & Cart/Checkout | #7 Pricing and Promotion Service<br>#8 Cart and Checkout Service | Pre-order buyer commerce: retail pricing rules, coupons, and cashback are evaluated during cart validation and checkout coordination before order creation. | Phase 2 (Pricing) / Phase 3 (Checkout) |
| **M06** | Order Management & Fulfillment | #9 Order Management Service<br>#11 Fulfillment and Delivery Service | Post-checkout lifecycle: order creation, item snapshots, cancellations, returns/exchanges coordinate directly with shipments, carrier tracking, and delivery status. | Phase 3 |
| **M07** | Payment & Financial Settlement | #10 Payment Service | Isolated financial boundary: payment intents, Razorpay gateway adapters, webhook verification, refunds, gateway reconciliation, and partner payout records. | Phase 3 |
| **M08** | Repair, Store & Workforce Operations | #12 Repair and Service Management Service<br>#13 Store and Location Service<br>#14 Workforce Management Service | RevoCart-operated physical & field operations: store master data, internal staff profiles/skills/schedules, and device repair booking/diagnosis/technician assignment. | Phase 4 |
| **M09** | Customer Support & Notifications | #15 Customer Support Service<br>#16 Notification Service | Customer & partner communications: support ticketing/queues/SLAs and centralized multi-channel delivery (Email via SES, SMS/OTP, website notifications). | Phase 4 |
| **M10** | Reporting, Analytics & Administration | #18 Reporting and Analytics Service | CQRS/event-driven operational & financial read models, dashboards, scheduled reports, and cross-platform administrative reporting. | Phase 5 |

### 3.2 Deployment Granularity Strategy (`PROPOSED — REQUIRES APPROVAL`)

> [!NOTE]
> **PROPOSED — REQUIRES APPROVAL:** Implement each of the **10 business modules** as a **modular deployable unit** (10 Spring Boot services initially, plus `revocart-eureka` for local dev and `revocart-gateway` for edge routing), rather than immediately deploying 18 separate services.

To ensure any of the 18 proposed services can be cleanly extracted into an independent deployable microservice later without re-architecting:

1. **Strict Internal Sub-Domain Isolation:** Inside multi-service modules (M02, M03, M04, M05, M06, M08, M09), each sub-service has its own internal package namespace (`partner` vs. `procurement`), its own distinct PostgreSQL schema or clearly prefixed/isolated tables, and **zero cross-sub-domain foreign keys or direct repository calls**.
2. **Contract-Based Sub-Domain Communication:** Sub-domains within the same module communicate via defined internal application service interfaces or domain events, matching the external REST/Kafka contracts they would use if split.
3. **Independent Extraction Trigger:** A sub-service (e.g., `Search and Discovery`, `Notification`, or `Fulfillment`) can be extracted into its own deployable Spring Boot service when scaling, release cadence, security isolation, or team ownership requires it.

> [!IMPORTANT]
> **OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE:** Confirm final deployment topology before scaffolding:
> - **Option A (Recommended):** 10 modular Spring Boot deployable services aligned 1:1 with the 10 business modules (plus Gateway & local Eureka).
> - **Option B:** 18 independent Spring Boot deployable services from Day 1, phased over Phases 1–5.
> - **Option C:** Hybrid (e.g., extracting Notification #16 and Search #17 early while keeping M02/M04/M05/M06/M08 bundled).

---

## 4. High-Level System Architecture

### 4.1 Component Topology

```mermaid
flowchart TB
    Clients["Web / Mobile / Admin Clients"] -->|"HTTPS"| ALB["Application Load Balancer + ACM"]
    ALB --> Gateway["revocart-gateway (Spring Cloud Gateway)"]

    subgraph LocalDev["Local Development Only"]
        Eureka["revocart-eureka (Port 8761)"]
    end

    Gateway -->|"lb:// (Local) / Cloud Map (AWS)"| Modules["10 Business Modules (Spring Boot / Java 25)"]
    Modules -.->|"Local Register/Discover"| Eureka

    Modules -->|"Service-Owned Schemas"| RDS["PostgreSQL (Amazon RDS)"]
    Modules -->|"Transactional Outbox / Events"| Kafka["Apache Kafka (Amazon MSK)"]
    Modules -->|"Cache / Rate Limit / Short-Lived State"| Redis["Redis (ElastiCache)"]
    Modules -->|"Media / Documents"| S3["Amazon S3 (Private Buckets)"]

    M03["M03: Catalog & Search"] -->|"Derived Index"| ES["Elasticsearch"]
    Modules -->|"Traces & Metrics"| Obs["OpenTelemetry + CloudWatch"]
    Modules -->|"Credentials"| Secrets["AWS Secrets Manager"]
```

### 4.2 Infrastructure & Edge Boundaries

- **`revocart-gateway`:** Edge routing, rate limiting, correlation ID injection, and gateway policies. Not a business domain service.
- **`revocart-eureka`:** Local development service registry (`http://localhost:8761/eureka/`). Must remain a separate Spring Boot application under the `local` Spring profile and must **never** be embedded into business services or production deployments.
- **Admin & Staff Client:** A client application consuming gateway-routed REST APIs, not a backend microservice.
- **No Shared Business Domain Library:** Shared JARs (if any) are strictly restricted to technical utilities (error DTOs, event envelope, correlation/tracing filters). Domain entities and business rules must never be shared across modules.

---

## 5. Phased Implementation Roadmap

Reconciling Section 17 of the architecture specification with the 10-module structure:

| Phase | Target Modules / Capabilities | Core End-to-End Business Outcome |
|---|---|---|
| **Phase 1: Platform Foundation** | `revocart-gateway`, `revocart-eureka` (local), **M01** (Identity & Access), **M02** (Partner onboarding/KYC), **M03** (Product Catalog core), **M04** (Inventory core) | Secure authentication/RBAC, partner onboarding, product definitions, and baseline stock tracking. |
| **Phase 2: Supply & Product Readiness** | **M02** (Procurement), **M04** (Refurbishment & Quality), **M03** (Search & Discovery), **M05** (Pricing & Promotions core) | Partner supply acceptance, `USED` device refurbishment & quality approval, `NEW`/`REFURBISHED` publication, search indexing, and retail pricing. |
| **Phase 3: Core Commerce** | **M05** (Cart & Checkout), **M06** (Order Management & Fulfillment), **M07** (Payment & Settlement) | Complete buyer purchase journey: cart, pricing/coupon validation, stock reservation, order placement, Razorpay payment/webhooks, and shipment delivery. |
| **Phase 4: RevoCart Operations** | **M08** (Repair, Store & Workforce), **M09** (Customer Support & Notifications) | Store discovery, internal workforce scheduling/assignment, repair booking/diagnosis/estimate approval, support ticketing, and SES/SMS/web notifications. |
| **Phase 5: Platform Intelligence** | **M10** (Reporting & Analytics), advanced search ranking, operational automation | Event-driven read models, sales/inventory/repair/partner-settlement reports, and executive dashboards. |

---

## 6. AWS Production Architecture Baseline

All production infrastructure components are **Proposed Baseline** (`PROPOSED — REQUIRES APPROVAL` for exact sizing and VPC CIDR/subnet plans):

- **Networking:** Amazon VPC with public subnets (ALB only) and private subnets (ECS Fargate tasks, RDS, ElastiCache, MSK, Elasticsearch). Zero public database/broker exposure.
- **Compute:** Amazon ECS with Fargate running immutable container images pulled from Amazon ECR.
- **Discovery:** AWS Cloud Map / ECS Service Discovery replacing local Eureka.
- **Database Hosting:** A single Amazon RDS for PostgreSQL cluster may host isolated databases/schemas per module/service initially, each with dedicated credentials and Flyway ownership, with the ability to split high-load modules (e.g., Inventory, Orders, Payments) onto dedicated instances later.
- **Secrets & IAM:** Least-privilege ECS IAM task roles; all DB credentials and third-party API secrets stored in AWS Secrets Manager.

---

## 7. Master Register of Open Decisions & Proposed Approvals

| ID | Category | Item | Status |
|---|---|---|---|
| **OD-01** | Platform | Pin exact compatible Java 25, Spring Boot, Spring Cloud, and Maven versions. | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **OD-02** | Architecture | Approve 10-module deployable packaging vs. 18-service deployment split (and repository strategy: mono-repo vs. multi-repo). | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **OD-03** | Security | Finalize JWT issuer, signing algorithm, access/refresh TTLs, refresh rotation, and service-to-service auth mechanism. | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **OD-04** | Infrastructure | Confirm adoption timing for Redis, Elasticsearch, and Amazon MSK vs. Phase 1 minimum viable stack. | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **OD-05** | Integrations | Select and contractually approve Indian KYC provider, Indian SMS provider, and Courier/Logistics aggregator. | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **OD-06** | Operations | Define production availability SLAs, auto-scaling thresholds, backup retention, and RPO/RTO disaster recovery targets. | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **OD-07** | Compliance | Define KYC/customer/financial data retention, anonymization, and deletion schedules. | `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` |
| **PA-01** | Structure | Reconciliation of 18 services into 10 modular documentation/service units with strict internal schema boundaries. | `PROPOSED — REQUIRES APPROVAL` |
| **PA-02** | API / Events | Standardized error payload, event envelope, Kafka topic naming, and module-level OpenAPI/PostgreSQL schemas. | `PROPOSED — REQUIRES APPROVAL` |
