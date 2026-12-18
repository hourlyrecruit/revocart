# 01 - Architecture Overview & Service Reconciliation

**Document Status (verified against repository 2026-12-15):** Implemented backend **source baseline** for 9 active business modules (M01, M03–M10) and 2 infrastructure applications, reconciled against the **expanded approved business and technical requirements**. Baseline modules are **`PARTIALLY IMPLEMENTED`** against expanded scope; many expanded requirements are `PLANNED` or `CONFIGURED ONLY`. Conflicting implemented behavior is documented as `OPEN BUSINESS DECISION` (no source behavior was changed by this documentation update).
**Scope:** Local multi-module backend in this repository. Changes are currently uncommitted.
**Execution status:** Static documentation verification only — no tests, Maven builds, Testcontainers, or services were run; execution status is **`NOT VERIFIED`**. Prior audit results are historical evidence.
**Companion documents:** requirements status in `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; ERDs in `05-service-erds.md`; sequence diagrams in `06-critical-workflow-sequence-diagrams.md`; data-flow/integration boundaries in `07-data-flow-and-external-integrations.md`.

---

## 1. Final Business Model

RevoCart is a **single retailer** (not a multi-vendor marketplace) that owns its inventory, sells `NEW` and `REFURBISHED` electronics, and acquires used mobiles from customers for inspection/refurbishment/resale.

### 1.1 Public Roles and Approved Identity Scope

Exactly two public application roles exist in the implemented baseline:

| Role | Implementation status | Purpose |
|---|---|---|
| `ADMIN` | `IMPLEMENTED` | Internal RevoCart operator. Manages customers, catalog, inventory, selling requests, appointments, orders, payments, support, and reporting. |
| `BUYER` | `IMPLEMENTED` | Customer. Buys products and sells used mobiles through the **same account**. Tracks own orders, payments, selling requests, notifications, and support tickets. |

- **Approved expanded scope:** Super Admin is an `ADMIN` **privilege flag**, not a separate role; granular Admin permission groups with Redis caching; MFA, password policy, and login lockout.
- **Current implementation:** Only `ADMIN`/`BUYER` roles exist (DB constraint in `V8__consolidate_public_roles.sql`). Fine-grained permission codes, `role_permissions`/`user_permissions`, JWT `permissions` claim, and identity-endpoint `@PreAuthorize` checks exist, but there is no permission-group model, no Redis permission cache, no Super Admin flag, no MFA/TOTP, no failed-login lockout, and password validation is length-only (`8–128`). Non-identity services check `hasRole('ADMIN')` only. Status: `PARTIALLY IMPLEMENTED`; decisions are `OPEN BUSINESS DECISION`.
- There is **no** `SELLER`, `PARTNER`, `AGENT`, warehouse, inspection, store-manager, delivery-partner, agent portal, seller portal, supplier portal, or partner procurement application. Internal workforce functions are not public roles.
- Legacy permission seed rows from retired modules remain in historical migrations; new databases still end with exactly `ADMIN` and `BUYER` roles after V8.

### 1.2 Approved Non-Negotiable Rules and Conflicts

1. **One customer account:** a `BUYER` can both purchase products and submit used-mobile selling requests (`IMPLEMENTED`).
2. **Buying:** `BUYER -> catalog -> cart -> checkout -> order -> payment -> fulfillment` exists; COD and Razorpay source flow, refunds/webhooks/audit/payment idempotency are implemented in M07. Remaining expanded scope includes dynamic catalog/attributes/variants, coupons/discounts, delivery/pickup, returns/invoices/reviews/recommendations, production Razorpay policy, and courier/shipping rules (`PARTIALLY IMPLEMENTED` / `PLANNED`).
3. **Customer acquisition stays inside RevoCart:** `BUYER` submits a selling request with **product photos only** → appointment → **mandatory physical inspection** → **face-to-face pricing** → **in-person payment recording** → collection → `COMPLETED` → inventory intake. Completed acquisition records must be immutable; there must be **no online offer/counter-offer workflow** (`OPEN BUSINESS DECISION` conflict: current code still implements online offer/accept/decline and statuses).
4. **Supplier purchasing is offline/external:** `External Supplier -> RevoCart Team -> Physical Product Receipt -> Admin Inventory Entry -> Quality Approval -> Product Availability`. Suppliers never register, authenticate, or access APIs. Supplier master, POs, supplier payments, and reconciliation are `PLANNED`.
5. **Roles are strictly `ADMIN` and `BUYER`.** The legacy `PARTNER` role was migrated to `BUYER` by identity migration `V8__consolidate_public_roles.sql`. Historical identity migrations V1/V3 retain legacy references for Flyway immutability.
6. **Inventory is RevoCart-owned and gated:** individual devices are tracked in M04 by brand/model/variant/IMEI or serial/acquisition cost/inspection/condition/refurbishment status/location/status. Devices only become `AVAILABLE` after required inspection, quality, refurbishment, catalog link, and admin approval (`IMPLEMENTED` baseline).
7. **Sellable product types are `NEW` and `REFURBISHED`.** `USED` is strictly an intake condition; it is never sold directly to buyers (`IMPLEMENTED`).
8. **Authorization is enforced at gateway and service layers:** `BUYER` cannot create/modify inventory or access admin resources; customer ownership is derived from JWT subject (`IMPLEMENTED` baseline). Expanded Super Admin/MFA/permission-group model remains `PLANNED`/`OPEN BUSINESS DECISION`.
9. **Uploads:** approved scope requires **product photos only** for acquisition submissions and private S3 storage. Current code accepts `IMAGE` and `DOCUMENT` attachment types and JPEG/PNG/WebP/PDF content types, and stores files on local filesystem (`OPEN BUSINESS DECISION` conflict; S3 `PLANNED`).
10. **Conflicts are documented, not silently resolved:** conflicts are recorded as `OPEN BUSINESS DECISION` in the traceability matrix and Section 7.

### 1.3 Participants

| Participant | Application Identity? | Public Role | Notes |
|---|---|---|---|
| RevoCart administrator | Yes | `ADMIN` | Operational management; bootstrapped by operator command; Super Admin privilege flag `PLANNED` |
| Customer (buyer and used-mobile seller) | Yes | `BUYER` | One account; owns orders, payments, selling requests, tickets, notifications |
| External supplier | No | None | Offline procurement; recorded by ADMIN via supplier stock receipts only |
| Internal staff | Optional staff account | No separate public role | Uses `ADMIN` role with identity permission codes; not an agent/seller/partner account; permission groups `PLANNED` |
| Payment gateway / notification / storage / courier providers | No | None | External integration boundaries; Razorpay client/checkout verification/webhooks/refunds implemented in source (production credentials/policy `OPEN BUSINESS DECISION`); S3/email/SMS/courier `PLANNED` |

---

## 2. Repository & Deployment Topology

- Maven multi-module monorepo rooted at `pom.xml`, Java 25, Spring Boot 4.1.3, Spring Cloud 2025.1.5, Springdoc 3.2.0.
- **2 infrastructure applications:** `revocart-eureka` (`8761`), `revocart-gateway` (`8080`).
- **9 business services:** M01, M03–M10. **M02 Partner Procurement Service was removed** from modules, routes, Docker/Postgres init, environment config, docs, and IDE Maven config.
- Every service owns its PostgreSQL database and Flyway migrations. There are 46 migrations defining 113 tables across 9 service databases; reporting has `report_snapshots` (1 table). No cross-service table access, foreign keys, or shared JPA entities.
- Gateway routes use Eureka discovery URIs (`lb://...`); public traffic enters through gateway port `8080`.
- **Prior audit evidence (historical, not re-verified in this pass):** `BUILD SUCCESS`, 200 tests, 0 failures/errors/skipped; reporting service failed startup (`RestClient.Builder` bean missing), catalog actuator health was DOWN, payments were simulated/direct-recorded at that time (M07 V3/V4 now add COD/Razorpay/refunds/webhooks/idempotency), and several client/route errors returned 500. See `docs/audit/PRODUCTION_READINESS.md`.

### 2.1 Architecture Diagram (current implementation and target gaps)

```mermaid
flowchart TB
  Client[API Clients] --> GW[revocart-gateway :8080<br/>Spring Cloud Gateway / JWT RS]
  GW --> EU[revocart-eureka :8761<br/>service registry]

  GW --> M01[M01 Identity :8081]
  GW --> M03[M03 Catalog & Search :8083]
  GW --> M04[M04 Inventory & Refurb :8084]
  GW --> M05[M05 Pricing & Checkout :8085]
  GW --> M06[M06 Order Fulfillment :8086]
  GW --> M07[M07 Payment :8087]
  GW --> M08[M08 Operations :8088]
  GW --> M09[M09 Support & Notifications :8089]
  GW --> M10[M10 Reporting :8090<br/>prior audit: startup failure<br/>source wiring repaired<br/>runtime NOT VERIFIED]

  M01 --- DB1[(revocart_identity)]
  M03 --- DB3[(revocart_catalog_search)]
  M04 --- DB4[(revocart_inventory_refurb)]
  M05 --- DB5[(revocart_pricing_checkout)]
  M06 --- DB6[(revocart_order_fulfillment)]
  M07 --- DB7[(revocart_payments)]
  M08 --- DB8[(revocart_operations)]
  M09 --- DB9[(revocart_support_notification)]
  M10 -.- DB10[(revocart_reporting<br/>baseline only)]

  M01 -. outbox/Kafka only .-> KAFKA[(Local Kafka :9092)]
  GW -. rate limit .-> REDIS[(Local Redis :6379)]
  M01 -. auth rate limit .-> REDIS
  M03 -. unused config/health probe .-> ES[(Local Elasticsearch :9200)]
  M08 -. unused config; local FS uploads .-> MINIO[(Local MinIO :9000)]

  classDef planned stroke-dasharray: 5 5;
  class KAFKA,REDIS,ES,MINIO planned;
```

### 2.2 Communication Diagram (implemented vs planned)

```mermaid
flowchart LR
  subgraph ImplementedSync[Implemented synchronous REST /internal/v1 with shared X-Internal-Token]
    M05 -->|product lookup| M03
    M05 -->|availability & reservation| M04
    M05 -->|create order| M06
    M07 -->|order lookup & payment-confirmed| M06
    M06 -->|reservation commit/release| M04
    M08 -->|acquired-device intake| M04
    M08 -->|record selling payment| M07
    M08 -->|customer notifications| M09
    M06 -->|order confirmation notification| M09
    M04 -->|catalog product validation| M03
    M10 -->|stats endpoints| M01
    M10 --> M03
    M10 --> M04
    M10 --> M06
    M10 --> M07
    M10 --> M08
    M10 --> M09
  end

  subgraph ActualAsync[Implemented asynchronous messaging]
    M01 -->|identity outbox events / DLT / consumer| KAFKA[(Kafka)]
  end

  subgraph Planned[Planned / approved target integrations]
    M07 -->|Razorpay client/verify/webhooks/refunds| RAZ[(Razorpay)]
    M09 -. email/SMS PLANNED .-> MSG[(Email/SMS providers)]
    M08 -. private S3 photos PLANNED .-> S3[(S3/MinIO)]
    M06 -. courier/shipment PLANNED .-> COURIER[(Courier providers)]
    M01 -. Config Server PLANNED .-> CFG[(Spring Cloud Config)]
  end

  classDef planned stroke-dasharray: 5 5;
  class RAZ,MSG,S3,COURIER,CFG planned;
```

### 2.3 Platform Requirement Status (summary)

| Requirement | Status | Evidence / gap |
|---|---|---|
| PostgreSQL per service, Flyway, HikariCP | `IMPLEMENTED` | 9 DBs in `docker/postgres/init-databases.sql`; Flyway migrations per service; Hikari config in YAML |
| Local Docker Compose infrastructure; Java services run from IDE | `IMPLEMENTED` | `docker/docker-compose.yml` (5 infra containers); local profiles; Maven Wrapper |
| REST + Kafka | `PARTIALLY IMPLEMENTED` | REST internal APIs across services; Kafka only in identity (starter/config in other 8 services, no business producers/consumers) |
| Gateway / Eureka / LoadBalancer | `IMPLEMENTED` | Gateway routes `lb://`, Eureka, LoadBalancer starter, JWT resource server |
| Spring Cloud Config Server | `PLANNED` | No config-server module, dependency, Compose service, or client import |
| Redis | `PARTIALLY IMPLEMENTED` | Gateway rate limiting and identity auth rate limiter; not used for permission caching/sessions |
| Java 25 / Spring Boot 4.x / Spring Security 7.x | `IMPLEMENTED` (static) | Java 25 and Boot 4.1.3 in POMs; Security starters Boot-managed; exact resolved Security version not re-verified at runtime |
| Observability (Actuator/Micrometer/Prometheus/Grafana/JSON logs/OTel) | `PARTIALLY IMPLEMENTED` / `CONFIGURED ONLY` / `PLANNED` | Actuator endpoints implemented; no Prometheus registry dependency, Grafana/Prometheus stack, OpenTelemetry, or JSON logging found |
| Testing/CI (JUnit 5, Mockito, Spring Boot Test, Testcontainers, GitHub Actions, protected main, Google Java Format) | `PARTIALLY IMPLEMENTED` / `PLANNED` / `NOT VERIFIED` | Test sources/deps present; only identity runs Failsafe ITs; 8 non-identity `*ApplicationIT` unexecuted; no `.github/` CI, no format plugin; branch protection `NOT VERIFIED` |
| Private S3 media/photo storage | `PLANNED` | MinIO properties present but no SDK; acquisition files stored on local filesystem |

### 2.4 Business Module Map

| Module | Service | Port | Database | Primary Ownership | Expanded-scope status |
|---|---|---|---:|---|---|---|
| M01 | `revocart-identity-service` | 8081 | `revocart_identity` | Users, roles/permissions, OTP/auth/JWT, customer profiles/listing, staff accounts, outbox admin | `PARTIALLY IMPLEMENTED` |
| M03 | `revocart-catalog-search-service` | 8083 | `revocart_catalog_search` | Master product catalog, categories/brands, buyer wishlist, admin catalog updates, internal product lookup | `PARTIALLY IMPLEMENTED` |
| M04 | `revocart-inventory-refurb-service` | 8084 | `revocart_inventory_refurb` | Authoritative stock (serialized + quantity), inventory locations/store mapping, supplier receipts, inspection/quality/refurbishment, availability, reservations/expiry, transfers, movement history, acquired-device intake | `PARTIALLY IMPLEMENTED` |
| M05 | `revocart-pricing-checkout-service` | 8085 | `revocart_pricing_checkout` | Cart, checkout preview, order placement coordination | `PARTIALLY IMPLEMENTED` |
| M06 | `revocart-order-fulfillment-service` | 8086 | `revocart_order_fulfillment` | Orders, buyer cancellation, admin status, internal order stats | `PARTIALLY IMPLEMENTED` |
| M07 | `revocart-payment-service` | 8087 | `revocart_payments` | Purchase payments (COD and Razorpay gateway), refunds, webhooks, reconciliation, immutable audit, selling payout recording, admin payment views | `PARTIALLY IMPLEMENTED` |
| M08 | `revocart-operations-service` | 8088 | `revocart_operations` | Stores/appointments and customer used-mobile acquisition (selling requests, lifecycle, messages, attachments, history, customer communication) | `PARTIALLY IMPLEMENTED` |
| M09 | `revocart-support-notification-service` | 8089 | `revocart_support_notification` | Support tickets, notifications (in-app), admin support handling, internal notification/stats | `PARTIALLY IMPLEMENTED` |
| M10 | `revocart-reporting-service` | 8090 | `revocart_reporting` | Read-only admin analytics/reporting aggregation over owning-service stats | `PARTIALLY IMPLEMENTED` |

### 2.5 Domain Ownership Rules and Conflict

- **Operations (M08)** owns selling requests, acquisition lifecycle/state history, customer communication/messages, appointments/visit scheduling, collection records, and acquisition history. Offer fields/endpoints exist in current code but conflict with approved face-to-face pricing (`OPEN BUSINESS DECISION`).
- **Inventory/Refurb (M04)** owns authoritative stock and availability: serialized devices, quantity stock, inventory locations, store-to-location mapping, reservations, receipts/adjustments/transfers, and movement/location history.
- **Payment (M07)** owns purchase payments, refunds, webhook events, immutable payment audit logs, reconciliation data, and selling payout records. Purchase payments support COD and Razorpay online checkout/verification/webhooks; selling payouts are direct records.
- **Catalog (M03)** owns product master data and price fields only. `stock_quantity` and the catalog stock-adjustment API were removed; M04 is the single stock authority (OD-08 approved direction, source `IMPLEMENTED`, runtime `NOT VERIFIED`). M08 remains the store master; M04 maps locations to store IDs logically.
- **Reporting (M10)** stores read-only report snapshots in `report_snapshots`; it reads internal stats endpoints and degrades individual sections if a service is unavailable.

---

## 3. Implemented Workflows

### 3.1 Buying (BUYER) — baseline

`Browse catalog (M03) -> Cart (M05) -> Checkout preview (M05) -> Reserve availability (M04) -> Create order (M06, PENDING_PAYMENT, reservation reference) -> Pay (M07 COD or Razorpay gateway) -> Order payment-confirmed (M06 CONFIRMED, reservation committed) -> Admin fulfillment/status (M06)`. Customers view/cancel only their own orders and view/pay only their own payments. Cart is persisted in `carts`/`cart_items`; checkout obtains authoritative availability from M04 and holds a row-locked reservation with configurable expiry. Order-create failure releases the reservation; cancellation releases active or committed stock. Catalog stock is never decremented or restored (`IMPLEMENTED` source, runtime `NOT VERIFIED`).

**Expanded-scope gaps:** dynamic attributes/variants, wishlist, coupons/discounts, delivery/pickup, shipping zones/rates/serviceability/subsidies, courier/shipments, invoices/GST, returns, reviews, recommendations, idempotency-key coverage outside M07 payments, Razorpay production integration.

### 3.2 Used-Mobile Acquisition (BUYER + ADMIN, M08 -> M04/M07/M09) — current vs approved

**Approved expanded scope:** `BUYER` submits selling request with **product photos only**; appointment (home/store visit); mandatory physical inspection; **face-to-face pricing**; **in-person payment recording**; completed records immutable; **no online offer/counter-offer workflow**; private S3 photo storage.

**Current implementation:**
1. `BUYER` submits a selling request (device details, home/store visit preference) and can upload attachments. Current code allows `IMAGE`/`DOCUMENT` attachment types and image/PDF content types, stored on local filesystem (`OPEN BUSINESS DECISION` conflict with product-photos-only/private S3).
2. `ADMIN` lists/reviews requests, updates notes/status, schedules/reschedules appointment (store slots supported), starts/completes inspection.
3. Current code includes admin offer creation and `BUYER` online `offer/accept` or `offer/decline` endpoints/statuses (`OPEN BUSINESS DECISION` conflict with approved requirement).
4. On acceptance, `ADMIN` records collection, initiates/records payout through payment service internal API (`PAYMENT_PENDING -> PAYMENT_COMPLETED` or `PAYMENT_FAILED`).
5. When request reaches `COMPLETED`, operations calls inventory internal `POST /internal/v1/inventory/acquired-devices` synchronously (idempotent per `sellingRequestId`); failure rolls back completion transaction. The inventory record then follows intake → inspection/quality → refurbishment (if required) → approval → available, or scrap.
6. Customer notifications are sent through support-notification internal API at lifecycle milestones (in-app only; email/SMS `PLANNED`).

State machine: `AcquisitionStatus` (see `03` and `05`). Terminal statuses have no outgoing transitions; DB-level immutability exists only for `identity_audit_logs` (`OPEN BUSINESS DECISION` on enforcing immutable completed acquisition records).

### 3.3 Supplier Stock Intake (External/Offline, ADMIN -> M04) — baseline

External supplier delivery is received physically by the RevoCart team. An `ADMIN` records a supplier stock receipt in inventory service: serialized units through `POST /api/v1/admin/inventory/supplier-stock`, or aggregate quantity stock through `POST /api/v1/admin/inventory/stock/receipts` (supplier name, optional invoice reference, product/variant/SKU, quantity, unit cost, location). Serialized units then go through inspection/quality/refurbishment and approval; approval makes the device `AVAILABLE` without touching Catalog stock. Quantity receipts increase M04 on-hand stock and write `RECEIVED` movements. No supplier identity, onboarding, portal, login, procurement application, or supplier route exists. Supplier master, purchase orders, supplier payments, and reconciliation are `PLANNED` (OD-09).

---

## 4. Gateway & Service Authorization Overview

- **Gateway (`revocart-gateway`):** JWT validation against identity JWKS; routes to 9 services via Eureka; permits health/docs/auth/public catalog/store/availability GETs/webhooks; denies `/api/v1/internal/**`; requires `ADMIN` for `/api/v1/admin/**`; requires `ADMIN` or `BUYER` for customer commerce/selling/support routes; strips untrusted identity headers (`X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token`) and re-injects verified JWT-derived identity headers; Redis-backed rate-limit filter with local fallback.
- **Services:** stateless JWT resource servers; `/api/v1/admin/**` guarded by `ADMIN`; customer endpoints guarded by `BUYER`; notifications allow `BUYER`/`ADMIN` with per-user ownership; public catalog/store/availability GETs permitted. Only identity admin endpoints enforce fine-grained permission authorities; other services enforce role only (`PARTIALLY IMPLEMENTED`).
- **Internal APIs:** `/internal/v1/**` are permitted at Spring Security filter level for service mesh/local calls but every internal controller validates the `X-Internal-Token` header in constant time (default local value `revocart-local-internal-token` via `REVOCART_INTERNAL_TOKEN`). Gateway denies external `/api/v1/internal/**` and has no route exposing `/internal/**`. Prior audit evidence: invalid/missing internal token returned 403 on catalog/inventory/orders/payments/operations/support but 500 on identity `/internal/v1/identity/stats` (`NOT VERIFIED` in this pass).
- **Known route caveat (prior audit evidence):** gateway routing/security matchers include unimplemented prefixes (catalog search, pricing product routes, repairs/workforce, webhook paths); requests to these returned downstream 500 rather than 404. See `docs/audit/API_INVENTORY.md`.
- **Security conflicts/decisions:** shared static internal token, ephemeral JWT key fallback when PEM unset, MFA/lockout/profile permission model, and token revocation behavior are tracked as gaps/`OPEN BUSINESS DECISION` in `02` and the traceability matrix.

---

## 5. Implementation Status

**Baseline:** 9 active business modules (M01, M03–M10) and 2 infrastructure applications (Eureka, Gateway) exist as the finalized-model backend source baseline; M02 Partner Procurement is retired. Prior audit evidence recorded a green 200-test build but runtime blockers (reporting startup failure, catalog actuator health DOWN, payments simulated/direct-recorded at that time, API error-contract defects). M07 now implements COD, Razorpay verification/webhooks, refunds, audit and idempotency; fresh 2026-12-17 payment checks passed (8 payment tests, 8 shared filter tests, live COD/retry). Other areas remain **`NOT VERIFIED`**.

**Expanded approved scope status summary:**

| Domain | Status | Key gaps/conflicts |
|---|---|---|
| Buyer ecommerce | `PARTIALLY IMPLEMENTED` | Catalog/cart/orders/payments (COD and Razorpay source flow), refunds/webhooks/audit/idempotency; variants/attributes, wishlist, coupons/discounts, reviews, recommendations, returns/invoices/GST, pickup, courier/shipping rules remain `PLANNED` or partial; production Razorpay credentials/policy `OPEN BUSINESS DECISION`; search SQL-only |
| Inventory & suppliers | `PARTIALLY IMPLEMENTED` | M04 is now the authoritative stock source for serialized devices and quantity stock; store-to-location mapping, reservations/expiry, quantity transfers, movement audit and low-stock queries are implemented at source level. Supplier master/POs/payments, low-stock notification channels and transfer approvals remain `PLANNED`/open (`NOT VERIFIED` runtime). |
| Customer acquisition | `PARTIALLY IMPLEMENTED` | Appointments/inspection/state machine/in-person payment recording/intake implemented; product-photos-only/private S3 conflict, online offer conflict, immutability partial |
| CMS/media | `PLANNED` | Homepage/campaigns/media library absent; MinIO config unused |
| Notifications | `PARTIALLY IMPLEMENTED` | In-app DB notifications; email/SMS/templates/logs/retries/escalation `PLANNED`; buyer inbox/read-unread implemented despite exclusion conflict |
| Identity/security | `PARTIALLY IMPLEMENTED` | JWT/refresh/OTP/rate-limit/identity permissions/audit trigger exist; MFA, lockout, password complexity, Super Admin flag, permission groups + Redis caching `PLANNED` |
| Platform/API/observability/testing | `PARTIALLY IMPLEMENTED` / `PLANNED` | REST+Kafka partial (identity only); Config Server, idempotency keys for flows other than M07 payments (`Idempotency-Key` filter exists for payment create/refund), Prometheus registry/Grafana/OTel/JSON logs, CI/format `PLANNED`; execution `NOT VERIFIED` |

Detailed API surface, schema, DTO, and security evidence per module is in `docs/modules/` and `docs/traceability/REQUIREMENTS_TRACEABILITY.md`. No frontend project exists in this repository.

---

## 6. Deviations, Conflicts & Proposed Items

| ID | Item | Status / evidence |
|---|---|---|
| D-01 | Acquisition upload storage and allowed files | `OPEN BUSINESS DECISION`: approved scope requires **product photos only** and private S3; current code uses local filesystem under `REVOCART_UPLOAD_DIR` (default `./data/uploads/acquisition`) and accepts `IMAGE`/`DOCUMENT` attachment types and JPEG/PNG/WebP/PDF content types. MinIO SDK is not in POMs. |
| D-02 | Online offer workflow | `OPEN BUSINESS DECISION`: current code implements admin offer + buyer `offer/accept|decline` and `OFFER_MADE`/`CUSTOMER_ACCEPTED`/`OFFER_DECLINED`; approved requirement is face-to-face pricing with no online offer workflow. |
| D-03 | Buyer notification inbox | `OPEN BUSINESS DECISION`: current code exposes `GET /api/v1/notifications`, `/unread-count`, `PATCH /{id}/read`, `POST /read-all`; approved exclusions state no buyer notification inbox/read-unread. |
| D-04 | Reporting internals and startup | `PARTIALLY IMPLEMENTED`: M10 aggregates read-only snapshots via `RestClient` and degrades downstream sections; prior audit found a missing `RestClient.Builder` bean causing startup failure. Phase C added an explicit builder bean; runtime remains `NOT VERIFIED`. |
| D-05 | Internal service auth | `PARTIALLY IMPLEMENTED` / `OPEN BUSINESS DECISION`: shared `X-Internal-Token` validated in constant time; stronger service-to-service auth pending decision. |
| D-06 | Acquisition completion transaction | `PARTIALLY IMPLEMENTED`: operations calls inventory intake synchronously inside completion handling; failure rolls back request completion transaction. Retry/outbox compensation not implemented. |
| D-07 | Payment gateway and payouts | `IMPLEMENTED` source: Razorpay client/verification, webhooks, refunds, COD, reconciliation, immutable audit, idempotency filter and V4 retry history; selling payouts are direct-recorded. Open decisions: production Razorpay credentials/flow, COD eligibility/limits, automatic refund on paid cancellation, settlement policy, real payout execution. |
| D-08 | Identity/payment/email/SMS/Kafka/Config Server integrations | `PLANNED`: email/SMS delivery, notifications templates/logs/retries, production Razorpay credentials/webhooks, S3, courier, Config Server, domain Kafka events beyond identity. |

---

## 7. Open Business Decisions

OD-08's architecture direction was **approved on 2026-12-16** and implemented at source level (Section 7.1). The remaining items below are recorded as `OPEN BUSINESS DECISION` and were **not** resolved by source changes during this documentation update.

| ID | Area | Decision needed / conflict |
|---|---|---|
| OD-01 | Acquisition pricing | Remove/disable online buyer offer accept/decline and use face-to-face pricing, or approve an exception? Handle existing offer fields/statuses/endpoints/data accordingly. |
| OD-02 | Acquisition uploads | Enforce product-photos-only uploads and private S3 storage; decide handling of current `DOCUMENT` attachment type and PDF content type, local files, access/privacy, scanning, retention. |
| OD-03 | Notifications exclusion | Remove/deprecate buyer notification inbox/read/unread endpoints/columns, or approve an exception? Decide in-app vs email/SMS scope. |
| OD-04 | Super Admin privilege | Define ADMIN privilege flag representation, grant/bootstrap rules, interaction with `IDENTITY_PERM_MANAGE`. |
| OD-05 | Permissions & caching | Permission groups vs flat codes; cross-service permission enforcement and token refresh/invalidation; Redis key/TTL/eviction; legacy retired-module permission seeds. |
| OD-06 | MFA/password/lockout | MFA scope (TOTP/WebAuthn/OTP), recovery; password complexity/breach policy; failed-login threshold/lock duration/unlock path. |
| OD-07 | Payments/refunds/COD | Razorpay production flow/methods/webhooks/signatures; refunds and paid-cancellation handling; reconciliation; webhook/refund idempotency policy; COD eligibility/limits. |
| OD-08 | Inventory/store/stock model | **Direction approved and implemented at source level; runtime `NOT VERIFIED`.** M04 is the single stock authority; catalog stock was removed; both serialized and quantity models, store-to-location mapping, reservations/expiry, quantity transfers and low-stock queries exist. Remaining configurable/pending details are listed in Section 7.1. |
| OD-09 | Supplier data depth | Minimum offline supplier master/PO/payment/reconciliation data and approvals (no supplier portal). |
| OD-10 | Shipping/courier/returns/warranty/GST | Shipping zones/rates/subsidies/serviceability, courier providers and shipment tracking, pickup vs delivery, returns/refunds/warranty policy, GST rates/invoice numbering/reporting. |
| OD-11 | CMS/media/recommendations | Homepage/campaign/CMS scope and media library; rule-based recommendation inputs/admin configuration (no ML, no Admin UI exception remains exclusion). |
| OD-12 | Kafka/Config Server/ES/reporting | Kafka domain event scope/topics/schemas/outbox rollout; Config Server backend/secrets; Elasticsearch unused vs implemented; reporting live aggregation vs read models and startup fix. |
| OD-13 | API/testing/CI/observability | Standard success envelope/error contract, validation ownership, idempotency; Failsafe/Testcontainers rollout and cross-service tests; GitHub Actions/branch protection/format; Prometheus/Grafana/OTel/JSON logging stack. |

Detailed requirement-level decisions and statuses are maintained in `docs/traceability/REQUIREMENTS_TRACEABILITY.md`.

### 7.1 OD-08 — Approved Direction (2026-12-16)

**Status:** direction approved; source implementation `IMPLEMENTED`; runtime `NOT VERIFIED` (no build, migration, test or service startup executed). Detailed plan: `docs/implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md`.

**Approved direction**

- M04 Inventory is the **single source of truth** for stock, movements, reservations, availability and adjustments. M03 Catalog owns product master data only.
- Both inventory models are supported: `SERIALIZED` units tracked by `inventory_devices` (IMEI/serial) and `QUANTITY` stock tracked by aggregate on-hand/reserved counts. Products are not forced into the serialized model.
- M08 owns the store master. M04 owns inventory locations and an explicit `warehouses.store_id` logical mapping; M04 does not access the M08 database.
- Checkout obtains authoritative availability from M04 and creates a concurrency-safe reservation. Orders carry an opaque reservation reference; payment confirmation commits the reservation and cancellation releases it. Catalog stock is never decremented independently.
- Supplier receipts and customer-acquisition intake increase inventory through M04 with source, cost, quantity/unit, condition and location preserved.
- Low-stock thresholds are configurable at product, variant and location level; movements are auditable with source, reason, actor, timestamp and reference.
- Admin stock transfers are supported for quantity stock; serialized device moves continue through the existing device-move operation.
- The catalog `stock_quantity` column and the catalog stock-adjustment API were removed in Catalog V3. Baseline catalog seed quantities are imported into M04 V3 at `MAIN-WH` with `OPENING_BALANCE` movements.

**Reservation lifecycle (implemented source behavior)**

| Event | M04 behavior |
|---|---|
| Checkout starts | M05 creates reservation `ACTIVE` with `CHECKOUT` reference, optional store, and a configurable expiry; stock is validated and held atomically (`FOR UPDATE`). |
| Order created | M06 stores `reservation_reference`; reservation remains `ACTIVE`. |
| Payment confirmed | M06 calls M04 commit; quantity stock on-hand/reserved are reduced and serialized units become `SOLD`. Commit is idempotent. |
| Payment not completed / abandoned | Reservation remains `ACTIVE` until the expiry job releases it (`EXPIRED`). Order remains `PENDING_PAYMENT`. |
| Order creation fails after reservation | M05 calls M04 release; stock is returned to availability. |
| Buyer/admin cancels order | M06 calls M04 release. A committed reservation is reversed (`RETURNED` for quantity, device returns to `AVAILABLE`); an active reservation is released/expired. |
| Payment gateway failure | Current M07 marks `purchase_payments.FAILED`; order stays `PENDING_PAYMENT`. A retry with the same `Idempotency-Key` creates a new payment row and keeps the failed row (M07 V4). No automatic cancellation is implemented because the payment-failure business rule is not approved. |

**Remaining configurable / unresolved details (not invented)**

1. Exact reservation TTL business value. Implemented as configurable `revocart.inventory.reservation-ttl` (ISO-8601, default operational `PT15M`) and scan interval `revocart.inventory.reservation-expiry-scan-ms` (default `60000`). The approved business TTL is pending.
2. Payment-failure and late-payment handling: whether to cancel the order immediately, attempt re-reservation, or allow a grace window; how a success after expiry should behave. These remain pending; current code surfaces a reservation conflict rather than inventing a rule.
3. Store routing/serviceability at checkout: M04 can filter availability/reservations by `storeId`, but M05 currently has no approved store-selection or pincode/serviceability rule, so checkout does not send a store.
4. Transfer approval workflow: quantity transfers are immediate `COMPLETED` business documents; multi-step approval/authorization is not approved.
5. Low-stock notification recipients/channels: thresholds and the low-stock query exist; notification delivery is blocked by OD-03 scope.
6. Reconciliation/backfill for non-seed deployments: the V3 seed imports only the baseline catalog quantities. Existing non-seed deployments need a one-time stock import through the admin stock API (no implicit migration of unknown data).
7. Runtime verification: migrations, concurrency behavior, expiry scheduling and cross-service calls remain `NOT VERIFIED` until an approved execution phase runs builds/tests.
