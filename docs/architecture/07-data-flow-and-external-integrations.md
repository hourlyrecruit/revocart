# 07 - Data Flow and External Integrations

**Document Status (verified against repository source/config 2026-12-15):** Describes the **implemented source baseline** (uncommitted working tree) for data ownership, internal data movement, PII-bearing stores, and external integration boundaries, reconciled against the expanded approved scope. Expanded external integrations are `PLANNED` / `SELECTED` / `CONFIGURED ONLY` and listed as `OPEN BUSINESS DECISION` where requirements conflict.

**Execution status:** Static documentation verification only; no builds, tests, services, or external integrations were run in this pass. Execution status is **`NOT VERIFIED`**. Prior audit runtime findings are historical evidence only.

**Related documents:** architecture overview/D-OD register `01`; API/security `02`; data ownership/events `03`; ERDs `05-service-erds.md`; sequences `06-critical-workflow-sequence-diagrams.md`; traceability `docs/traceability/REQUIREMENTS_TRACEABILITY.md`; protected key/Kafka notes under `docs/development/` (unchanged).

---

## 1. High-Level Data Flow (Implemented + Planned Boundaries)

```mermaid
flowchart TB
  subgraph Clients["Clients (external; no frontend app in this repo)"]
    Buyer[Buyer client]
    AdminClient[Admin client]
  end

  GW["revocart-gateway :8080<br/>JWT via identity JWKS, role matchers,<br/>header stripping/injection, rate limit (Redis + local fallback),<br/>X-Correlation-Id"]

  Buyer -->|HTTPS/JSON + Bearer JWT| GW
  AdminClient -->|HTTPS/JSON + Bearer JWT| GW

  subgraph Services["RevoCart services (synchronous internal REST /internal/v1/** with shared X-Internal-Token)"]
    M01[M01 Identity :8081]
    M03[M03 Catalog :8083]
    M04[M04 Inventory :8084]
    M05[M05 Pricing/Checkout :8085]
    M06[M06 Orders :8086]
    M07[M07 Payments :8087]
    M08[M08 Operations :8088]
    M09[M09 Support/Notifications :8089]
    M10[M10 Reporting :8090]
  end

  GW -->|lb:// routes via Eureka| M01
  GW -->|lb:// routes| M03
  GW -->|lb:// routes| M04
  GW -->|lb:// routes| M05
  GW -->|lb:// routes| M06
  GW -->|lb:// routes| M07
  GW -->|lb:// routes| M08
  GW -->|lb:// routes| M09
  GW -->|lb:// routes| M10

  subgraph DBs["PostgreSQL (:5433 local Compose; 9 databases, 113 tables)"]
    DB01[(revocart_identity)]
    DB03[(revocart_catalog_search)]
    DB04[(revocart_inventory_refurb)]
    DB05[(revocart_pricing_checkout)]
    DB06[(revocart_order_fulfillment)]
    DB07[(revocart_payments)]
    DB08[(revocart_operations)]
    DB09[(revocart_support_notification)]
    DB10[(revocart_reporting — 1 table)]
  end

  M01 --- DB01
  M03 --- DB03
  M04 --- DB04
  M05 --- DB05
  M06 --- DB06
  M07 --- DB07
  M08 --- DB08
  M09 --- DB09
  M10 --- DB10

  M05 -->|product lookup| M03
  M05 -->|availability & reservation| M04
  M05 -->|create order| M06
  M07 -->|order lookup + payment-confirmed| M06
  M04 -->|product lookup| M03
  M06 -->|reservation commit/release| M04
  M06 -->|in-app notifications| M09
  M08 -->|acquired-device intake| M04
  M08 -->|record/query selling payments| M07
  M08 -->|in-app notifications| M09
  M10 -.->|internal stats endpoints; prior audit startup failure, source fix applied| M01
  M10 -.-> M03
  M10 -.-> M04
  M10 -.-> M06
  M10 -.-> M07
  M10 -.-> M08
  M10 -.-> M09

  subgraph LocalShared["Local/shared runtime infrastructure"]
    PG[(PostgreSQL :5433)]
    Kafka[(Kafka :9092)]
    Redis[(Redis :6379)]
    FS[[Local filesystem REVOCART_UPLOAD_DIR<br/>./data/uploads/acquisition]]
    ES[(Elasticsearch :9200<br/>configured; unused by catalog logic)]
    MinIO[(MinIO :9000/:9001<br/>configured; no SDK/use)]
  end

  DB01 --- PG
  DB03 --- PG
  DB04 --- PG
  DB05 --- PG
  DB06 --- PG
  DB07 --- PG
  DB08 --- PG
  DB09 --- PG
  DB10 --- PG
  M01 <-->|identity outbox relay / consumer / DLT| Kafka
  M01 -->|auth rate limiter keys m01:ratelimit:*| Redis
  GW -->|gateway rate limiter| Redis
  M08 -->|acquisition attachment bytes (current)| FS
  M03 -. unused ES health probe .-> ES
  M04 -. unused MinIO config in several services .-> MinIO

  Razorpay[Razorpay PSP<br/>client/verify/webhooks/refunds implemented; production config open]
  subgraph PlannedExternal["PLANNED external boundaries (not implemented)"]
    EmailSMS[Email/SMS providers<br/>OTP + notifications PLANNED]
    S3[Private S3-compatible storage<br/>product photos only PLANNED]
    Courier[Courier/shipping provider<br/>PLANNED]
    Config[Config Server + secrets<br/>PLANNED]
  end

  M07 -->|client/verify/webhooks/refunds| Razorpay
  M01 -.-> EmailSMS
  M09 -.-> EmailSMS
  M08 -.-> S3
  M06 -.-> Courier
  M01 -.-> Config
  GW -.-> Config

  classDef planned stroke-dasharray: 5 5;
  class EmailSMS,S3,Courier,Config,ES,MinIO,Kafka,Redis,FS,PG planned;
```

**Reading notes:**
- Only M01 identity has implemented Kafka outbox/relay/consumer/DLT (`IMPLEMENTED` identity-only). Other services declare Kafka starter/YAML configuration but have no producers/consumers (`CONFIGURED ONLY`). See `03` §3.3 and `06` §7.
- Elasticsearch client/health is configured in M03 but catalog search is SQL/PostgreSQL-backed; prior audit found `/actuator/health` DOWN due ES client `compatible-with=9` vs local ES 8.17. MinIO/S3 properties exist in YAML (`revocart.storage.*`) in catalog, inventory, orders, operations, support and reporting without MinIO SDK usage (`CONFIGURED ONLY`); acquisition uploads currently go to local filesystem (`IMPLEMENTED` baseline, conflicts OD-02).
- Reporting aggregation calls internal stats endpoints; prior audit recorded a missing `RestClient.Builder` bean causing startup failure. Phase C added an explicit builder bean; runtime remains `NOT VERIFIED` (D-04).
- No GraphQL, message queue other than Kafka, cache persisted business data, or shared database tables exist.

---

## 2. Service Data Ownership & Flow Inventory

| Service / DB | Authoritative data owned | Consumed from others (internal REST) | Exposed for others | PII / sensitive content |
|---|---|---|---|---|
| M01 Identity / `revocart_identity` (12 tables) | Users, credentials (`password_hash`), roles, flat permissions, refresh sessions, OTP challenges, audit logs, outbox/processed/replay records | None (local validation only) | JWKS; `GET /internal/v1/identity/stats` (counts); Kafka account-status events/consumer | Email, phone, full name, BCrypt password hash, hashed refresh tokens, OTP hashes, device_info, audit metadata |
| M03 Catalog / `revocart_catalog_search` (1 table) | `catalog_products` (SKU, price, specs, image URL, status; no stock counter) | None (does not call other services) | Public catalog/categories/brands; internal product lookup/stats | None intended (public product data); admin actor not stored in catalog |
| M04 Inventory / `revocart_inventory_refurb` (12 tables) | Authoritative serialized/quantity stock, inventory locations + store mapping, supplier receipts, devices (IMEI/serial), inspection/quality/refurb, reservations, transfers, movements | Catalog product lookup; receives acquisition intake from M08 | Public availability; internal availability/reservation/intake/stats; admin stock APIs | Customer name/phone/city/state on acquired devices, IMEI/serial, inspection findings, acquisition cost, actor IDs |
| M05 Pricing/Checkout / `revocart_pricing_checkout` (2 tables) | Carts + items (product/price snapshots) | Catalog product lookup; M04 availability/reservation/release; Order creation | None inbound internal | Customer UUID, cart contents/product snapshots; no payment data |
| M06 Orders / `revocart_order_fulfillment` (3 tables) | Orders, order item snapshots, status history, reservation reference | M04 reservation commit/release; notifications to M09; inbound payment confirmation/lookup from M07; inbound order creation from M05 | Internal order APIs/stats to M07/M05/M10 | Shipping name/phone/address, user UUID, order/payment/reservation references, status history actor IDs |
| M07 Payments / `revocart_payments` (5 tables) | Purchase payments (COD/gateway, `idempotency_key`), selling payments, refunds (idempotency key per payment), webhook events, immutable payment audit logs | Order lookup/confirmation via M06; Razorpay gateway | Buyer/admin payment, refund and audit APIs; internal selling-payment/refund/stats APIs; payment webhooks | User/customer UUID, payment references (`RC-PAY`/`RC-SPAY`), method, gateway references, no card/UPI credentials stored |
| M08 Operations / `revocart_operations` (8 tables) | Stores, appointments/history, selling requests + offer/inspection/collection/payment fields, status history, messages, attachments metadata, audit logs | Inventory intake; Payment selling-payment recording; Notification creation | Public stores/slots; buyer/admin acquisition APIs; internal appointment/store/selling-request APIs; file download | Customer name/phone/email/address, device IMEI/serial, device photos/docs metadata, offer/collection/payment info, internal notes, message content |
| M09 Support/Notifications / `revocart_support_notification` (3 tables) | Support tickets/messages, in-app notifications/read state | None outbound | Buyer/admin support/notifications APIs; internal notification creation + stats | User UUIDs, ticket subjects/descriptions/messages, notification titles/messages (may reference orders/acquisition), internal notes |
| M10 Reporting / `revocart_reporting` (0 tables) | None (stateless response aggregation) | Internal stats endpoints of M01/M03/M04/M06/M07/M08/M09 | Admin analytics/reports APIs | Aggregated counts/sums only returned in responses; no reporting DB persistence |

**Cross-cutting data rules:**
- Ownership is by JWT `sub`; cross-customer access returns 404 where scoped.
- No cross-service FKs; identity IDs are stored as UUID references and denormalized labels/PII snapshots in downstream DBs (operations appointments, inventory acquired devices, orders shipping addresses).
- Audit logs: identity `identity_audit_logs` append-only via trigger; `selling_request_audit_logs`, `order_status_history`, `appointment_history`, `inventory_movements`, `outbox_replay_audit` are append-by-convention, **not DB-enforced immutable**. Unified/tamper-evident cross-service audit is `PARTIALLY IMPLEMENTED`/`PLANNED` (OD-13).

---

## 3. Internal Data Movement Details

### 3.1 Synchronous REST (Implemented Baseline)

| Flow | Direction | Data transferred | Notes / failure behavior |
|---|---|---|---|
| Checkout product validation | M05 → M03 `GET /internal/v1/catalog/products/{id}` | Product id, name, price, currency, status | Inside `@Transactional`; no timeout/retry/circuit breaker; status validation only |
| Checkout availability | M05 → M04 `GET /internal/v1/inventory/availability/{id}` | Authoritative available units | Cart add/update validation; optional store id not sent today |
| Checkout reservation | M05 → M04 `POST /internal/v1/inventory/reservations` | reference, CHECKOUT, customer, line items | Row-locked reservation with configurable expiry; conflict returns 409; no timeout/retry |
| Order creation | M05 → M06 `POST /internal/v1/orders` | userId, item snapshots, totals, shipping address, reservationReference | On success M05 clears cart; failure releases the M04 reservation (best effort) |
| Reservation release | M05/M06 → M04 `POST .../reservations/{ref}/release` | reference, reason | Order-create failure and buyer/admin cancellation; active hold or committed sale reversed |
| Order notification | M06 → M09 `POST /internal/v1/notifications` | userId, type/title/message, related ORDER id | In-app row creation; client catches RuntimeException and logs warning (best-effort, failure swallowed); no retry/outbox |
| Payment order lookup | M07 → M06 `GET /internal/v1/orders/{id}` | Order detail (owner, status, total, currency, number) | Ownership requirement verified in M07 (mismatch → 404) |
| Payment confirmation | M07 → M06 `POST /internal/v1/orders/{id}/payment-confirmed` | paymentId, paymentReference, actorId | Order transitions `PENDING_PAYMENT → CONFIRMED` (idempotent for already paid states) and notifies; payment status becomes `PENDING_COD`, `SUCCESS`, or `FAILED` |
| Payment idempotency | Client → M07 `POST /api/v1/payments` via gateway | `Idempotency-Key` header (max 120 chars) | Shared `IdempotencyFilter` caches 2xx-4xx by key/path/user and does not cache 5xx; non-`FAILED` payment replays, `FAILED` retry creates a new row with the same key (V4) |
| Inventory catalog link | M04 → M03 `GET /internal/v1/catalog/products/{id}` | product validation | On intake/approval; no stock adjustment call |
| Reservation commit | M06 → M04 `POST .../reservations/{ref}/commit` | reference, reason | On payment confirmation; quantity on-hand/reserved reduced or device marked SOLD; late/expired reference returns 409 |
| Acquisition completion intake | M08 → M04 `POST /internal/v1/inventory/acquired-devices` | Selling request/device/customer/offer/inspection data | Synchronous inside completion transaction; failure rolls back completion; idempotent by unique `selling_request_id` |
| Selling payment recording | M08 → M07 `POST /internal/v1/selling-payments` | request/customer/amount/method/outcome/reference/actor | Direct record (`RC-SPAY...`), not real payout; no idempotency key; M08 then updates status/history/notification |
| Acquisition notifications | M08 → M09 `POST /internal/v1/notifications` | userId, type/title/message, related SELLING_REQUEST id | Fired on submission, status changes, schedule/reschedule, inspection, offer, collection, payments; in-app only |
| Reporting stats aggregation | M10 → M01/M03/M04/M06/M07/M08/M09 `GET /internal/v1/.../stats` | Aggregate counts/sums maps | Per-section `available=false` catch for client/network errors; startup blocked historically per D-04 |
| Internal token validation | Every inbound internal controller | `X-Internal-Token` compared constant-time | Gateway has no `/internal/**` route; services permit `/internal/**` at filter level and enforce in controllers. Prior audit: identity stats returned 500 on bad token |

### 3.2 Asynchronous Data (Implemented vs Configured Only)

- **M01 Identity (`IMPLEMENTED`):**
  - Outbox envelope fields: eventId, eventType, version, occurredAt/timestamp, producer `revocart-identity-service`, correlationId, aggregateId, payload (exact fields in `OutboxService`/`EventEnvelope`).
  - Topics: producer constant `revocart.identity.account-status.v1` (`UserAccountStatusChanged`); consumer listens `revocart.workforce.staff.v1` (default) for `StaffOffboarded`, group `revocart-identity-service`, DLT `revocart.identity.staff-offboarded.DLT`.
  - Idempotency ledger `processed_events(event_id, consumer_group)`; replay audit `outbox_replay_audit`; retry columns V6. See protected docs under `docs/development/KAFKA-*.md`.
- **M03–M10:** Kafka starter/YAML config only (`CONFIGURED ONLY`); no business outbox tables or producers/consumers. Cross-service data flow remains synchronous REST.

### 3.3 Redis Usage (`IMPLEMENTED` — Rate Limiting Only)

- Gateway rate limiter: Redis-backed fixed-window filter with local in-process fallback; policy limits default 120/min, login 10/min, OTP 5/min, checkout 20/min, payments 20/min (`application.yml`).
- Identity auth rate limiter: Redis keys under `m01:ratelimit:*` with local fallback; default 10/min; not an account-lockout mechanism.
- **Not used for permission caching, sessions, carts, reservations, or business data.** Permission groups + Redis caching are `PLANNED` / `OPEN BUSINESS DECISION` OD-05.

---

## 4. External Integration Boundaries & Status

| Boundary | Approved requirement | Current repository state | Evidence label | Decision / next gate |
|---|---|---|---|---|
| Payment gateway (Razorpay) | Razorpay purchase payment flow, webhooks/signature verification, refunds, COD, reconciliation | `RazorpayClient`, `PaymentWebhookController` (`POST /api/v1/webhooks/payments/razorpay`), refund and audit APIs, `payment_refunds`/`payment_webhook_events`/`payment_audit_logs` (V3); `Idempotency-Key` filter and purchase/refund keys (V3/V4) | `IMPLEMENTED` source; production Razorpay configuration `PLANNED` (OD-07) | OD-07: production credentials/flow/methods, COD limits, refund-on-cancellation policy, reconciliation rules, webhook secret handling |
| Selling payout provider | Record in-person payment for acquisition; payout mechanism/tax/KYC open | M07 `POST /internal/v1/selling-payments` stores admin-recorded outcome/method/reference; no bank/UPI transfer execution | `PARTIALLY IMPLEMENTED` (recording only) / `OPEN BUSINESS DECISION` | OD-07: payout timing, provider, KYC/tax, failure retry |
| Email/SMS providers | OTP delivery, lifecycle notifications, templates, logs, retries, escalation | No provider/SDK/adapter/templates/delivery tables; local OTP `devCode` via profile; notifications persisted in-app only; buyer inbox/read-unread exists though approved exclusion says no buyer inbox | `PLANNED`; inbox conflict `OPEN BUSINESS DECISION` OD-03 | OD-03/OD-12: provider selection, channels, templates, delivery logs/retries/escalation, inbox removal/exception |
| Acquisition file storage | **Product photos only** in private S3-compatible storage | Local filesystem `REVOCART_UPLOAD_DIR` default `./data/uploads/acquisition`; random storage key; JPEG/PNG/WebP/PDF allowed; attachment types `IMAGE`/`DOCUMENT`; 10MB per file/25MB request; MinIO properties present but no SDK/use | `PARTIALLY IMPLEMENTED` baseline; target `PLANNED`; conflict `OPEN BUSINESS DECISION` OD-02 | OD-02: reject non-photo types/PDF, migrate local files, S3 bucket/encryption/access URLs, malware scan/retention. Do not require documents/invoices/identity docs |
| Courier/shipping | Delivery/pickup modes, shipping zones/rates/subsidies, courier assignment/tracking webhooks, labels | Orders store single shipping address + flat configurable `shipping_fee`; no courier integration; `/api/v1/webhooks/fulfillment/**` route placeholder no handler; statuses only `CONFIRMED/PACKED/SHIPPED/DELIVERED/CANCELLED` | `PLANNED` | OD-10: provider(s), serviceability, tracking, pickup, returns/warranty, GST invoices |
| Config Server & secrets | Centralized configuration management | No config-server module/dependency/compose service/import; local YAML + env overrides; JWT PEM optional ephemeral fallback; static internal token; DB credentials via env | `PLANNED` (Config Server); local config `IMPLEMENTED` | OD-12: backend, secret storage/rotation, profile strategy; see protected `JWT-KEY-MANAGEMENT.md` |
| Kafka domain events | Event-driven workflows where approved | Only identity outbox/consumer/DLT implemented; rest configured only; StaffOffboarded producer absent (workforce not implemented) | `PARTIALLY IMPLEMENTED` identity only; broader `PLANNED` | OD-12: events/topics/schemas/outbox rollout; D-06 compensation |
| Elasticsearch | Search projection/indexing if approved | Compose service + catalog YAML config; catalog search implemented via PostgreSQL; prior audit health DOWN due unused ES client mismatch | `CONFIGURED ONLY` (unused); SQL search `IMPLEMENTED` | OD-12: implement projection/events or remove/disable ES client/health |
| MinIO/S3 local service | Object storage for media | Compose service + YAML `revocart.storage.*` properties in catalog, inventory, orders, operations, support and reporting; no MinIO SDK dependency or code usage | `CONFIGURED ONLY` | OD-02/OD-11: storage architecture for acquisition photos + product media library |
| GST invoicing/e-invoicing | GST invoices/reports as expanded scope | M06 V4 has GST invoice/invoice-item/credit-note/debit-note tables and fulfillment APIs; external e-invoicing/GST filing and reporting remain incomplete | `PARTIALLY IMPLEMENTED` (source) / `PLANNED` external filing | OD-10: tax rates, invoice numbering, e-invoicing integration, credit notes/reporting |

Outbound external calls exist for M07 Razorpay (`RazorpayClient` to `RAZORPAY_BASE_URL` when configured). Other outbound calls are internal service base URLs (`revocart.services.*`) and JWKS retrieval (gateway/services validate using configured JWK URI; identity validates locally with key pair). Local compose infrastructure is for development; no external production endpoints or secrets are committed.

---

## 5. Data Classification, PII & Protection Controls

| Data category | Where stored | PII/sensitivity | Current controls | Gaps / decisions |
|---|---|---|---|---|
| Account identity & credentials | M01 `user_accounts`, `refresh_sessions`, `otp_challenges` | High (email/phone/full name, BCrypt password, hashed tokens/OTP) | BCrypt hashing for passwords/OTP; opaque refresh tokens stored as hash; JWT RS256; no plaintext secrets returned except local profile `devCode` | MFA/TOTP was removed; lockout and password complexity/breach checks exist (OD-06); local ephemeral JWT key fallback if PEM unset; no production secret manager (OD-12) |
| Security/audit events | M01 `identity_audit_logs`; operations `selling_request_audit_logs`; orders `order_status_history`; inventory `inventory_movements`; outbox replay audit | Medium/High (actor IDs, actions, metadata, correlation IDs) | Identity audit trigger blocks UPDATE/DELETE; correlation IDs via MDC; auth audit includes refresh reuse | Other audit/history tables not DB-immutable; no unified audit export/store (OD-13) |
| Customer profile & order shipping | M06 `orders` (ship name/phone/address), M08 `selling_requests`/`appointments` (contact/address), M04 acquired device customer fields | High (contact, address, device IMEI/serial) | Owner/admin authorization; gateway strips client identity headers; ownership checks return 404 | PII denormalized across services; no field-level encryption/masking configured; retention/erasure policy not defined (OD-13) |
| Product photos & attachment metadata | M08 `selling_request_attachments` + local FS `REVOCART_UPLOAD_DIR` | Medium/High (device photos, potential documents if PDF accepted) | Auth + owner/admin download; random storage key; path traversal guard; size/type check | Current local FS/PDF/DOCUMENT conflicts with approved product-photos-only + private S3; no malware scanning, encryption at rest, signed URLs, lifecycle/retention (OD-02) |
| Payments | M07 `purchase_payments`, `payment_refunds`, `payment_webhook_events`, `payment_audit_logs`, `selling_payments` | High (amounts, method, gateway references, customer/order linkage, webhook payloads) | Owner/admin filters; checkout and webhook HMAC signature checks; immutable payment audit trigger; no card numbers/CVV or gateway secrets stored in DB; selling payouts are direct-recorded | Production Razorpay credentials/secret management, gateway tokenization/PCI scope, webhook payload retention and settlement policy remain open (OD-07) |
| Support & notifications | M09 tickets/messages/notifications | High (free-text user content, internal notes, notification content) | Role/ownership filters; internal notes hidden from customers in service queries; internal token for internal creation | Buyer inbox/read-unread conflicts approved exclusion (OD-03); no delivery logs/retention; user-generated content moderation/abuse controls unspecified |
| Uploaded file storage | Local filesystem outside DB | High (photos/documents) | Service-owned directory; download auth | Not encrypted/versioned/backed up by code; S3 planned; backups/DR runbooks not in repo |
| Configuration & secrets | Env vars, local `.env` (not to commit), YAML defaults | High if real credentials | `.env.example` template; env overrides; no hardcoded production secrets found for external providers | Static internal token, optional ephemeral JWT keys, no vault/Config Server (OD-05/OD-12) |
| Observability logs | stdout/log files via Spring logging pattern with `correlationId` MDC | Medium (could include identifiers/exception details) | Correlation IDs; no structured JSON logging configured; no audit of log access | Log redaction/PII policy, JSON logging, OTel/Grafana/Prometheus/Grafana stack are `PLANNED` (OD-13) |

### 5.1 Transport & Access Controls (`IMPLEMENTED` baseline)

- Client → gateway: JWT bearer tokens (RS256) validated via identity JWKS; gateway route matchers: public auth/catalog/store/availability GETs and webhook paths; `/api/v1/admin/**` requires `ADMIN`; buyer/operations routes grouped `ADMIN|BUYER` with stricter method guards; `/api/v1/internal/**` denied.
- Header trust boundary: gateway strips `X-User-Id`, `X-User-Roles`, `X-User-Permissions`, `X-Staff-Id`, `X-Internal-Token` from client requests and injects verified values from JWT (and resolves `X-Correlation-Id`).
- Service-to-service: shared static `X-Internal-Token` constant-time comparison in controllers; gateway has no route for `/internal/**`; services expose internal ports directly on local host topology.
- Identity inconsistency: only identity service performs DB account-status/`tokenVersion` validation for its own endpoint requests; gateway and other services trust signed JWT until expiry after logout/status revocation (SEC-04). Production service-to-service auth/mTLS/rotation is `OPEN BUSINESS DECISION` D-05.
- Uploaded file access: authenticated owner/ADMIN check before streaming local file; no signed/time-limited URLs; local storage permissions depend on host filesystem.
- CORS configured for localhost origin patterns with credentials; correlation/rate-limit headers exposed (see `02` §4).

---

## 6. Data Retention, Immutability & Consistency Constraints

- **Identity audit:** append-only trigger (V4) rejects UPDATE/DELETE. Outbox replay audit rows are append-only by convention.
- **Completed acquisition immutability:** approved requirement says completed acquisition records must be immutable; current DB has no trigger/constraint on `selling_requests` or its child history/messages/attachments/audit logs. Service mutation endpoints operate on records regardless of status (dedicated workflow state checks prevent some transitions, but row updates/deletes are not blocked). `OPEN BUSINESS DECISION` OD-01/OD-13; do not claim implemented.
- **Orders/inventory/payments history:** status/history/movement tables are append-by-convention; `payment_audit_logs` is immutable via trigger (V3), and other history tables have no DB immutability triggers. Purchase payment statuses include COD/refund states, and refund records exist in `payment_refunds`.
- **Retention/deletion:** no retention schedules, GDPR/DPDP erasure/anonymization flows, export endpoints, or backup/DR configuration in repository (`PLANNED`/`NOT VERIFIED`).
- **Consistency:** no distributed transactions/XA/outbox for cross-service commerce flows. Synchronous internal REST calls happen inside local DB transactions at several points (M05 checkout, M06 order/reservation, M07 payment creation, M08 acquisition completion/intake). Operations completion→inventory intake relies on local rollback + inventory idempotency; M05 checkout releases the reservation when order creation fails; M06 commits on payment and releases on cancellation; M07 `POST /payments` uses the shared `Idempotency-Key` filter and stores the key on the payment row, and a retry after `FAILED` creates a new row with the same key (V4); paid-order cancellation does not automatically refund (OD-07). Reservation expiry is asynchronous (scheduled release). See `03` §3–4 and `06` §2/§4.

---

## 7. Deviations, Conflicts & Open Business Decisions

OD-08's inventory direction was approved on 2026-12-16 and source-implemented; its remaining configurable details are recorded in `01` §7.1. All other unresolved items remain **documented only**; this documentation pass did not change their behavior.

| ID | Data/integration issue | Required decision |
|---|---|---|
| D-01 / OD-02 | Uploads accept `IMAGE`/`DOCUMENT` + PDF on local filesystem; approved **product photos only** + private S3 | Decide rejection rules for `DOCUMENT`/PDF, migration of local files, S3 provider/bucket/encryption/access URLs, malware scanning, retention |
| D-02 / OD-01 | Online offer fields/endpoints/states conflict with face-to-face pricing/no online offer | Decide removal/disable/exception and data migration; determine immutable snapshot of face-to-face price at completion |
| D-03 / OD-03 | Buyer notification inbox/read-unread implemented though approved exclusion says no inbox; email/SMS/templates/logs/retries/escalation unimplemented | Decide inbox removal/exception and omni-channel notification architecture |
| D-05 | Shared static internal token for service-to-service data flows | Decide production auth model (mTLS/workload identity/rotation/network segmentation) |
| D-06 | Acquisition completion→inventory intake sync REST inside transaction; no compensation/outbox | Decide transactional boundary, outbox/event vs sync, retry/compensation semantics |
| D-07 / OD-07 | Razorpay client/verification, webhooks, refunds, COD, reconciliation, immutable audit and idempotency are implemented in source; selling payouts remain direct-recorded; paid-order cancel does not auto-refund | Decide production Razorpay credentials/merchant flow, COD eligibility/limits, automatic refund on paid cancellation, settlement/reconciliation policy, payout provider/KYC/tax |
| OD-08 | **Direction approved and source-implemented; runtime `NOT VERIFIED`.** M04 is the single stock authority; catalog stock removed; serialized/quantity models, store mapping, reservations/expiry, transfers and low-stock queries exist. Remaining pending: business TTL, payment-failure/late-payment rules, checkout store routing/serviceability, transfer approvals, low-stock notification channels. | Verify runtime; decide remaining configurable details with business input |
| OD-09 | No supplier master/PO/payment/reconciliation data despite offline supplier purchasing scope | Decide minimum data/approval/reconciliation workflow (no supplier portal) |
| OD-10 | No courier/shipping zones/returns/warranty/GST invoice data flows | Decide shipping/pickup/courier/tracking/returns/warranty/GST rules and external providers |
| OD-11 | No CMS/media library/recommendations/reviews data; wishlist CAT-07 is implemented at source level | Decide scope, media storage, recommendation rule inputs, customer content rules |
| OD-12 | Kafka domain events only identity; Config Server absent; ES unused; MinIO configured unused; reporting architecture/resilience open (startup wiring repaired at source level) | Decide event rollout/topics/schemas/outbox, config backend/secrets, ES disposition, object storage use, reporting architecture |
| OD-13 | API error contract/idempotency gaps; audit immutability partial; no unified audit/retention; no structured logging/observability/CI | Decide API/validation/idempotency contract, immutable audit/completion guarantees, retention/PII policy, observability/CI stack |
