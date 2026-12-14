# 02 — API, Security & Integration Standards

**Document Status:** Planned Baseline — Pending Architectural Review & Approval  
**Project Phase:** Planning → Technical Documentation → Architecture Review → Approval → Implementation  
**Source Specification:** `RevoCart_Backend_Architecture_Technical_Specification.md`

---

## 1. REST API Design Standards

All synchronous external and internal service APIs follow consistent REST over HTTPS conventions.

### 1.1 Core API Conventions

| Concern | Approved Standard | Implementation Rule |
|---|---|---|
| Protocol & Format | HTTPS / JSON | UTF-8 JSON payloads; `application/json` content type (`multipart/form-data` only where file upload is explicitly specified, or pre-signed S3 upload URLs). |
| Versioning | `/api/v1` URI prefix | Every public endpoint starts with `/api/v1/<resource>`. Breaking changes require `/api/v2`. |
| Resource Naming | Plural nouns, kebab-case | e.g., `/api/v1/purchase-orders`, `/api/v1/repair-jobs`. Avoid RPC-style verbs except explicit state transitions (e.g., `POST /api/v1/orders/{id}/cancel`). |
| Pagination | Zero-based indexing (`PROPOSED — REQUIRES APPROVAL`) | Query params: `?page=0&size=20&sort=createdAt,desc`. Enforce max `size` limit (e.g., 100) to prevent unbounded queries. |
| Timestamps | ISO-8601 UTC | Store and transmit timestamps in UTC (`Instant` / `OffsetDateTime`, e.g., `2026-12-14T11:13:51Z`). Client converts for local display. |
| Monetary Amounts | Minor units or `BigDecimal` + ISO Currency (`OPEN DECISION`) | Represent amounts explicitly with currency code (`INR` `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` if multi-currency is ever needed). Never use floating-point (`float`/`double`) for money. |
| Correlation ID | `X-Correlation-Id` (`PROPOSED — REQUIRES APPROVAL`) | Gateway generates a UUID if missing, propagates downstream via HTTP headers and Kafka headers, and echoes it in responses and logs. |
| Idempotency | `Idempotency-Key` header | Mandatory for retry-sensitive mutating operations (checkout initiation, order creation, payment initiation, refund requests, webhooks). |
| DTO Isolation | Strict DTO boundary | Controllers accept Request DTOs with Jakarta Bean Validation (`@Valid`) and return Response DTOs. Never expose JPA `@Entity` classes. |

### 1.2 Standard Pagination Wrapper (`PROPOSED — REQUIRES APPROVAL`)

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 142,
  "totalPages": 8,
  "first": true,
  "last": false
}
```

### 1.3 HTTP Status Code Policy

| Status Code | Usage Rule |
|---|---|
| `200 OK` | Successful `GET`, `PUT`, `PATCH`, or synchronous action with response body. Never return `200` for business failures. |
| `201 Created` | Resource created (`POST`). Include `Location` header where appropriate. |
| `202 Accepted` | Asynchronous command accepted for background/event processing (e.g., report generation, bulk reindex). |
| `204 No Content` | Successful `DELETE` or state mutation returning no body. |
| `400 Bad Request` | **Project standard** for malformed JSON, missing fields, or Bean Validation failures. |
| `401 Unauthorized` | Missing, expired, or invalid authentication token/credentials. |
| `403 Forbidden` | Authenticated caller lacks required role, workforce permission, or resource ownership. |
| `404 Not Found` | Resource does not exist or caller is unauthorized to discover its existence. |
| `409 Conflict` | Duplicate idempotency key mismatch, optimistic locking/concurrency conflict, or invalid state conflict (e.g., reserving already-sold serial). |
| `422 Unprocessable Entity` | Semantically invalid business operation (`OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`: standardize whether business rule violations return `400` or `422`). |
| `429 Too Many Requests` | Rate limit exceeded (login, OTP, KYC, checkout/payment endpoints). |
| `500 Internal Server Error` | Unhandled server error. Never expose stack traces, SQL errors, or internal hostnames. |
| `502 / 503 / 504` | Downstream provider or upstream service unavailable/timed out. |

### 1.4 Standardized Error Response Schema (`PROPOSED — REQUIRES APPROVAL`)

All modules and `revocart-gateway` must emit errors matching this structure (aligned with Section 6.4 of the architecture spec):

```json
{
  "timestamp": "2026-12-14T11:13:51Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed for one or more fields.",
  "path": "/api/v1/carts/items",
  "correlationId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "fieldErrors": [
    {
      "field": "quantity",
      "code": "MIN_VALUE",
      "message": "Quantity must be at least 1"
    }
  ]
}
```

---

## 2. Gateway Routing & Edge Policies

`revocart-gateway` (Spring Cloud Gateway) is the single public HTTP entry point:

- **Explicit Allow-Listed Routes:** Only documented public `/api/v1/**` routes are exposed through the gateway. Internal-only endpoints (`/internal/**` or `/actuator/**`) must **never** be exposed via public gateway routes.
- **Discovery-Driven Routing:** Uses `lb://revocart-<module-or-service>` via Spring Cloud LoadBalancer (backed by Eureka in `local` profile and AWS Cloud Map in production).
- **Gateway Responsibilities:** TLS termination (at ALB in AWS), correlation ID injection, rate limiting (Redis-backed), CORS policy, request size limits, and initial JWT verification/forwarding (`PROPOSED — REQUIRES APPROVAL`).

---

## 3. Authentication, Authorization & Identity Security

### 3.1 Role & Workforce Permission Model

```mermaid
flowchart LR
    Identity["User Identity (M01)"] --> PublicRoles["Public Application Roles: ADMIN, BUYER, PARTNER"]
    Identity --> StaffLink["Internal Staff Linkage (M01 + M08 Workforce)"]
    StaffLink --> JobFn["Job Functions: TECHNICIAN, SUPPORT_AGENT, STORE_OPERATOR, WAREHOUSE_STAFF, QUALITY_STAFF"]
    JobFn --> Perms["Fine-Grained Scoped Permissions + Assigned Store/Location"]
```

1. **Public Roles:** Strictly `ADMIN`, `BUYER`, `PARTNER`.
   - Multi-role assignment (e.g., a user being both `BUYER` and `PARTNER`) is allowed **only** when explicit approval rules permit it (`OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`).
   - KYC verification state and partner approval state are business attributes in M02, **not** security roles.
2. **Workforce Permissions:**
   - Technicians, support agents, store operators, warehouse staff, and refurbishment/quality staff authenticate as internal workforce users linked to M08 Workforce records.
   - Access is enforced via **least-privilege permissions** scoped by job function, assigned store/warehouse location, and assigned work items (e.g., a support agent can only access assigned or queue-permitted tickets; a technician can only mutate assigned repair jobs).
3. **Resource Ownership Enforcement:**
   - `BUYER` calls must enforce `resource.buyerId == caller.userId` at the service layer.
   - `PARTNER` calls must enforce `resource.partnerId == caller.partnerId` at the service layer.

### 3.2 Token, Session & Service-to-Service Security (`OPEN DECISION`)

> [!IMPORTANT]
> **OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE:** The following security design specifications must be finalized before implementing M01 and `revocart-gateway`:
> 1. Identity mechanism: Self-hosted JWT + Refresh Token in M01 vs. external OIDC/OAuth2 IdP (e.g., AWS Cognito / Keycloak).
> 2. Access token signing algorithm (RS256/ES256 JWKS recommended `PROPOSED — REQUIRES APPROVAL`), issuer, audience, and TTL (e.g., 15 min access, 7–30 day rotating refresh token).
> 3. Refresh token rotation, reuse detection, and immediate revocation on logout/deactivation/permission change (e.g., Redis token blocklist or session versioning).
> 4. Service-to-service authentication: mTLS / signed internal service tokens / OAuth2 client credentials over private VPC subnets.
> 5. Adaptive password hashing algorithm (Argon2id or BCrypt via Spring Security `PasswordEncoder` — `PROPOSED — REQUIRES APPROVAL`).

**Non-negotiable Token Rules:**
- **Never** store raw KYC numbers (Aadhaar/PAN), raw passwords, or sensitive PII inside JWT claims.
- Propagate authenticated principal context and correlation ID across internal REST calls and Kafka events (via safe identifiers only).

### 3.3 Data Privacy, KYC, Payment & File Security

| Domain | Mandatory Security Controls |
|---|---|
| **KYC & PII** | Obtain explicit consent; store verification references and outcome statuses rather than raw government IDs wherever possible; encrypt sensitive fields at rest and in transit; never expose KYC files on public URLs; restrict access to authorized compliance/admin reviewers; audit every KYC view/decision. |
| **Payments** | Never store raw card numbers, CVV, or gateway secrets outside Payment Service (M07). Verify Razorpay webhook HMAC signatures before processing. Mask sensitive fields in all logs. |
| **File Storage (S3)** | Validate file type via magic-byte/MIME content inspection (not file extension alone). Enforce strict file size and count caps. Store in **private** S3 buckets; issue short-lived pre-signed URLs for authorized upload/download. Virus/malware scanning requirement: `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`. |
| **Rate Limiting** | Apply Redis-backed rate limits on login, OTP send/verify, password reset, KYC submission, coupon redemption, and payment initiation. |
| **Audit Logging** | Immutable audit logs required for admin actions, role/permission changes, KYC decisions, partner approvals/suspensions, inventory adjustments, refunds, payouts, and workforce assignments. |

---

## 4. External Backend Integrations Governance

All third-party integrations must sit behind **service-owned adapter interfaces** inside the owning module. Provider SDK models must never leak into domain models or other modules.

| Integration | Proposed Provider | Owning Module | Integration & Resilience Rules |
|---|---|---|---|
| **Payment Gateway** | Razorpay | **M07** Payment | Secrets in AWS Secrets Manager; mandatory `Idempotency-Key`; verify webhook signatures; reconcile uncertain/timed-out statuses via Razorpay Query API before failing/retrying. |
| **Maps & Geolocation** | Google Maps Platform | **M08** Store & Location | Geocoding, store distance/service-area lookup; bounded timeouts; cache non-volatile store coordinates in PostgreSQL/Redis. |
| **KYC Verification** | Authorized Indian KYC Provider (`OPEN DECISION` selection) | **M02** Partner Management (with M01 identity workflow) | Consent capture required; store provider transaction ID & verification outcome; asynchronous webhook/polling reconciliation. |
| **SMS & OTP** | Selected Indian SMS Provider (`OPEN DECISION` selection) | **M09** Notification (coordinated with M01 OTP/auth) | DLT template compliance (`OPEN DECISION` for India SMS); rate-limited OTP dispatch; never log OTP codes. |
| **Email Delivery** | Amazon SES | **M09** Notification | Template rendering, bounce/complaint webhook handling, retry with backoff & DLQ. |
| **Shipping & Logistics** | Courier Aggregator or Direct Carriers (`OPEN DECISION` selection) | **M06** Fulfillment & Delivery | Label generation, pickup scheduling, idempotent carrier tracking webhooks, discrepancy reconciliation. |
| **Object Storage** | Amazon S3 | Owning modules via controlled storage adapter | Private buckets, server-side encryption (SSE-S3/KMS), pre-signed short-lived URLs, metadata stored in owning DB. |
| **Error Reporting** | Sentry (or equivalent) | Cross-cutting observability | Scrub PII, auth tokens, payment payloads, and KYC attributes before event transmission. |

---

## 5. Cross-Cutting Caching & Search Consistency Rules

### 5.1 Redis Usage Rules

- **Authoritative Source:** PostgreSQL is always authoritative for orders, payments, inventory, and partner data. Redis is **never** a primary system of record.
- **Key Namespacing (`PROPOSED — REQUIRES APPROVAL`):** `<env>:<module>:<entity>:<id>`, e.g., `prod:m03:catalog:product:123` or `prod:m01:ratelimit:otp:+91...`.
- **Mandatory TTLs:** Every Redis key must have an explicit TTL and documented invalidation trigger (event-driven eviction or short TTL).
- **Permitted Use Cases:** Reference/catalog read caching, API rate limiting, short-lived OTP/verification state, temporary cart/checkout coordination. Distributed locks are prohibited unless failure/expiry semantics are explicitly designed and approved.

### 5.2 Elasticsearch Consistency Rules

- **Derived Index:** Elasticsearch (owned by M03 Search & Discovery) is strictly a **derived, rebuildable** read index.
- **Authoritative Boundaries:** Product Catalog (M03) owns product content; Inventory (M04) owns stock availability; Pricing (M05) owns final retail prices.
- **No Checkout Authorization from Search:** Search results must never be treated as authoritative proof of stock availability or final price during checkout.
