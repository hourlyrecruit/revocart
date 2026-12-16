# RevoCart Kafka Usage Audit

**Audit date:** 2026-12-15
**Method:** POM/config/package inspection, source review of producers/consumers/outbox/retry/DLT code, test review, runtime verification during isolated smoke test (identity outbox rows + Kafka consumer subscription).

**Classification legend (per service):** `PRODUCER AND CONSUMER`, `PRODUCER ONLY`, `CONSUMER ONLY`, `CONFIGURATION ONLY`, `NOT USING KAFKA`.

---

## 1. Headline Finding

**Kafka is configured in all 9 business services but is NOT used for inter-service business communication.** All business workflows (catalog → cart/checkout → orders → payments → inventory/acquisition/support/notifications) communicate via synchronous internal REST calls. Kafka is actively implemented only inside `revocart-identity-service`:

- a **transactional outbox producer** publishing identity account-lifecycle events, and
- a **staff-offboarded consumer** with retry/DLT/idempotency infrastructure.

The other 8 business services have only the Spring Kafka starter, `spring.kafka.bootstrap-servers`/consumer group properties, and empty `event/consumer` + `event/producer` `package-info.java` placeholders. Gateway and Eureka do not use Kafka.

---

## 2. Per-Service Classification

| Service | Classification | Evidence |
|---|---|---|
| `revocart-identity-service` | **PRODUCER AND CONSUMER** | `OutboxService`, `OutboxRelayScheduler` (producer via `outbox_events`), `StaffOffboardedConsumer` (`@KafkaListener` on `revocart.workforce.staff.v1`), `KafkaConsumerConfig`, retry/DLT config, outbox/replay admin APIs, runtime outbox rows + consumer partition assignment |
| `revocart-catalog-search-service` | **CONFIGURATION ONLY** | `spring-boot-starter-kafka` + `spring.kafka` bootstrap/group-id in `application.yml`; empty `event/consumer/package-info.java`, `event/producer/package-info.java`; no `@KafkaListener`, `KafkaTemplate`, producer/consumer classes |
| `revocart-inventory-refurb-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code |
| `revocart-pricing-checkout-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code |
| `revocart-order-fulfillment-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code |
| `revocart-payment-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code |
| `revocart-operations-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code |
| `revocart-support-notification-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code |
| `revocart-reporting-service` | **CONFIGURATION ONLY** | Same as above; no Kafka code (and service fails startup for unrelated `RestClient.Builder` reason) |
| `revocart-gateway` | **NOT USING KAFKA** | No Kafka dependency/config/code |
| `revocart-eureka` | **NOT USING KAFKA** | No Kafka dependency/config/code |

---

## 3. Producer Details (Identity Transactional Outbox)

**Code:**
- `com.revocart.identity.event.producer.OutboxService` — enqueues outbox rows within the identity DB transaction when business state changes.
- `com.revocart.identity.event.producer.OutboxRelayScheduler` — polls due rows, claims them, publishes to Kafka, updates status/retry scheduling.
- Entity/table: `outbox_events` (entities `OutboxEvent`, `OutboxReplayAudit`; migrations V6 retry tracking, V7 replay audit/permissions).
- Admin APIs: `GET /api/v1/admin/outbox-events/failed`, `GET /api/v1/admin/outbox-events/{eventId}`, `POST /api/v1/admin/outbox-events/{eventId}/replay` protected by `IDENTITY_OUTBOX_READ`/`IDENTITY_OUTBOX_REPLAY`.

**Events observed/implemented:**
| Event type | Topic | Enqueue trigger (observed paths) |
|---|---|---|
| `OtpRequested` | `revocart.identity.account-status.v1` | OTP request (`AuthServiceImpl.requestOtp`) |
| `UserAccountRegistered` | `revocart.identity.account-status.v1` | Buyer registration (`AuthServiceImpl.register`) |
| `UserAccountStatusChanged` | `revocart.identity.account-status.v1` | Account status change paths (admin status update/activation etc.) |

**Runtime evidence (smoke identity DB):**
- Table `outbox_events` columns: `id, aggregate_id, event_type, topic, payload, status, retry_count, created_at, published_at, next_retry_at, last_error, failed_at`.
- 7 rows, all `PUBLISHED`, `retry_count = 0`: `OtpRequested` (2), `UserAccountRegistered` (3), `UserAccountStatusChanged` (2), all on `revocart.identity.account-status.v1`.
- Kafka client version observed: 4.2.2.

**Configuration:**
- `revocart.identity.outbox.relay-enabled` default true; poll interval 5000 ms; batch size 50; max attempts 5; initial retry 5000 ms; multiplier 2.0; max retry delay 300000 ms; jitter 0.2; claim timeout 300000 ms.
- Claiming uses PostgreSQL `FOR UPDATE SKIP LOCKED` to avoid duplicate workers; send timeout 3 s; publishes outside DB transaction; successful publish marks `PUBLISHED`, clears retry fields (retains `retry_count` history); failure increments retry count, stores short non-sensitive `last_error`, schedules exponential backoff with jitter; exhausted rows become `FAILED` (no automatic retry; admin replay resets to `PENDING`, resets retry scheduling, writes replay audit row).
- Known at-least-once behavior: crash between Kafka send and DB status update can duplicate delivery; consumers must remain idempotent (documented in `docs/development/KAFKA-OUTBOX-RETRY.md` and `KAFKA-OUTBOX-RECOVERY.md`, preserved unchanged).

**Producer tests:** `OutboxRelaySchedulerTest` (9), `OutboxClaimingIT` (3), `OutboxReplayIT` (6) — all passing under identity module.

---

## 4. Consumer Details (Identity Staff Offboarded)

**Code:** `com.revocart.identity.event.consumer.StaffOffboardedConsumer` + `config.KafkaConsumerConfig` + `ProcessedEvent` entity/repository (`processed_events` table for idempotency).

**Subscription:**
- Topic: `revocart.workforce.staff.v1`
- Consumer group: `revocart-identity-service`
- `auto-offset-reset: earliest`; concurrency 1.
- Runtime smoke evidence: identity consumer subscribed and joined partition 0 of `revocart.workforce.staff.v1`.
- Handler behavior: processes staff-offboarded event (identified by event type/payload with `eventId`/`userId` validation) to deactivate/offboard the staff user account and record processed event. No in-repo producer exists for this topic today (operations service is "CONFIGURATION ONLY" and has no producer); the topic is external/future workforce integration.

**Error handling:**
- Retry: max attempts 3, initial interval 1000 ms, multiplier 2.0, max interval 10000 ms, jitter 250 ms.
- Non-retryable failures (invalid JSON, missing `eventId`, unsupported event type, missing/malformed `userId`) go directly to DLT handling.
- DLT topic: `revocart.identity.staff-offboarded.DLT`; DLT publish timeout 5000 ms; `resetStateOnRecoveryFailure=false` — if DLT publication fails, retry state is retained and the original record is not acknowledged so redelivery retries DLT publication.
- Idempotency via `processed_events` (`ProcessedEventRepository`) to skip duplicates.
- `revocart.identity.kafka.consumer-enabled` default true; configurable via env.

**Consumer tests:** `StaffOffboardedConsumerTest` (5), `StaffOffboardedConsumerIT` (12) — all passing under identity module.

---

## 5. Topics & Events Summary

| Topic | Direction | Service | Events / Purpose | Producer in repo? | Consumer in repo? | Provisioning |
|---|---|---|---|---|---|---|
| `revocart.identity.account-status.v1` | Outbound | identity | `OtpRequested`, `UserAccountRegistered`, `UserAccountStatusChanged` | Yes (identity outbox relay) | No | Not explicitly created by repo scripts; relies on broker auto-create or ops provisioning |
| `revocart.workforce.staff.v1` | Inbound | identity | Staff offboarded events | No (external/future) | Yes (identity) | Not created by repo scripts; package docs note pre-create if auto-create disabled |
| `revocart.identity.staff-offboarded.DLT` | DLT | identity | Dead-letter records from consumer | Yes (consumer error handler) | No | Not created by repo scripts |

No other topics/events exist in active code. Other services' `event/*/package-info.java` contain only documentation placeholders.

---

## 6. Actual Communication Diagram

```
                         ┌────────────────────────────────────────────┐
                         │           revocart-identity-service        │
                         │                                            │
  register / OTP /       │  Auth domain tx inserts outbox_events      │
  account status change ─┼─► OutboxService (same local DB tx)         │
                         │        │                                   │
                         │        ▼ poll every 5s / claim SKIP LOCKED│
                         │  OutboxRelayScheduler ──► Kafka producer   │
                         │        │                     │             │
                         └────────┼─────────────────────┼─────────────┘
                                  │                     ▼
                                  │        topic: revocart.identity.account-status.v1
                                  │        (OtpRequested, UserAccountRegistered,
                                  │         UserAccountStatusChanged)
                                  │        ── no in-repo consumer ──► (external/future)
                                  │
                                  │        topic: revocart.workforce.staff.v1
                                  │        (no in-repo producer) ──► StaffOffboardedConsumer
                                  │                                   group: revocart-identity-service
                                  │                                   retry x3 → DLT
                                  │                                   idempotency: processed_events
                                  │                                   DLT: revocart.identity.staff-offboarded.DLT
                                  │
   All other 8 business services: Kafka starter + spring.kafka config + empty event package stubs
   (NO producer, NO consumer, NO listeners, NO KafkaTemplate)

   Actual business communication between services:
   identity ←(sync internal REST stats)─ reporting (reporting fails startup)
   inventory/pricing/orders ──(sync RestClient + X-Internal-Token)──► catalog
   pricing ──(sync RestClient)──► orders
   orders ──(sync RestClient)──► catalog, notifications
   payments ──(sync RestClient)──► orders
   operations ──(sync RestClient)──► inventory, payments, notifications
   reporting ──(sync RestClient)──► identity, catalog, inventory, orders, payments, operations, support

   NO Kafka arrows exist between business services.
```

---

## 7. Configuration & Operations Notes

- All 9 business services' `application.yml` include `spring.kafka.bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}` and `spring.kafka.consumer.group-id: ${spring.application.name}` / `auto-offset-reset: earliest`; this is generic scaffolding copied to services that do not use Kafka.
- Identity additionally configures consumer concurrency/retry/DLT and outbox properties.
- No Kafka topic creation scripts in repo or Docker init; Kafka container is a single-broker local setup. Production topic provisioning/replication/ACLs/security (SASL/TLS) are not configured.
- No Kafka consumer for the identity-published account-status events exists in the repository; no producer for workforce staff events exists in the repository.
- Runtime smoke confirmed identity outbox persisted and published 7 events and the consumer joined the workforce topic; this validates infrastructure wiring, not end-to-end inter-service business messaging.

---

## 8. Error Handling & Reliability Assessment

| Concern | Status | Notes |
|---|---|---|
| Outbox atomicity with business DB write | IMPLEMENTED | Outbox rows inserted in same local transaction as identity state changes |
| Claiming/multi-instance relay safety | IMPLEMENTED | `FOR UPDATE SKIP LOCKED` claiming with claim timeout |
| Publisher retry/backoff/jitter | IMPLEMENTED | Exponential retry with jitter; max attempts 5; then FAILED needing admin replay |
| Publisher failure visibility/replay | IMPLEMENTED | Failed events listing/detail/replay APIs + `outbox_replay_audit`; permissions seeded |
| Consumer retry | IMPLEMENTED | 3 attempts with exponential backoff/jitter |
| Consumer DLT | IMPLEMENTED | DLT publish timeout; if DLT publish fails state retained and original not acknowledged |
| Consumer idempotency | IMPLEMENTED | `processed_events` dedupe |
| Duplicate delivery risk | KNOWN | Kafka send + DB status update not atomic; at-least-once semantics |
| Serialization/malformed handling | IMPLEMENTED (identity) | Non-retryable cases routed to DLT |
| Other services' event handling | NOT IMPLEMENTED | No code; config-only |
| Monitoring/alerting for lag/failed outbox/DLT | NOT IMPLEMENTED | No metrics/dashboards/alert config in repo |
| Topic provisioning / security (TLS/SASL/ACLs) | NOT IMPLEMENTED | Local plaintext broker; no provisioning scripts |

---

## 9. Tests

| Test class | Module | Tests | Focus |
|---|---|---:|---|
| `OutboxRelaySchedulerTest` | identity | 9 | Polling, claim, success/failure, retry/backoff behavior |
| `OutboxClaimingIT` | identity | 3 | Postgres claiming concurrency (`SKIP LOCKED`), claim timeout |
| `OutboxReplayIT` | identity | 6 | Failed event replay, audit rows, permissions/flow |
| `StaffOffboardedConsumerTest` | identity | 5 | Consumer validation/retry/DLT/idempotency paths (unit) |
| `StaffOffboardedConsumerIT` | identity | 12 | Testcontainers Kafka integration: retry, DLT failure, processed events |
| Foundation tests | other 8 services | 1–3 each | Context/config/foundation only; no Kafka assertions (no Kafka code) |

All 35 identity Kafka-related tests passed in `.\mvnw.cmd clean verify` (identity total 137: 96 unit + 41 IT). No runtime test published a workforce event to verify the consumer end-to-end in smoke; consumer subscription was observed in runtime logs.

---

## 10. Conclusion & Recommendations

**Conclusion:** Kafka is genuinely implemented and hardened **only in identity** (outbox producer + staff-offboarded consumer). In the other eight business services Kafka is configuration/dependency-only. **There is no Kafka-based business communication between services**, and no business workflow currently depends on Kafka delivery. Reporting/degradation or business consistency does not rely on Kafka.

**Recommendations (not applied during audit):**
1. Decide whether to keep Kafka starter/config in unused services; remove unused config/dependencies or implement planned event flows deliberately.
2. Provision topics/DLT explicitly (IaC/ops), enable broker auth/TLS/ACLs in non-local environments, and add outbox lag/failed event/DLT monitoring/alerts.
3. If account-status events are meant to be consumed, implement actual consumers/reporting projections; otherwise document them as integration-ready only.
4. Ensure a workforce producer exists (or mark the consumer as future-ready) before relying on it operationally.
5. Add end-to-end Kafka tests (produce → consume → account change) and cross-service contract tests if Kafka choreography is expanded.
