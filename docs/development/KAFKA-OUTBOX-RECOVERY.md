# Kafka Transactional Outbox Recovery (Identity Service)

This document describes Phase 3 administrative recovery for failed outbox events in `revocart-identity-service`.

## Scope

This behavior is implemented only in `revocart-identity-service`. Phase 1 retry, Phase 1.1 claiming, Phase 2 consumer reliability, and Phase 2.1 consumer hardening remain unchanged.

## Failed event lifecycle

1. A business transaction saves an `outbox_events` row with status `PENDING`.
2. `OutboxRelayScheduler` polls due `PENDING` rows and publishes them to Kafka.
3. After 5 failed attempts, the event becomes `FAILED`.
4. `FAILED` events remain in PostgreSQL and are not retried automatically.
5. An administrator lists or inspects the failed event.
6. An authorized administrator replays the event.
7. Replay sets the event back to `PENDING`, resets retry scheduling, and records an audit row.
8. The relay publishes the replayed event again.
9. On success, the event becomes `PUBLISHED`.

## Administrative APIs

Base path: `/api/v1/admin/outbox-events`

Required permissions:

- `IDENTITY_OUTBOX_READ`: list and inspect failed events.
- `IDENTITY_OUTBOX_REPLAY`: replay failed events.

Both permissions are granted to `ADMIN`.

### List failed events

`GET /api/v1/admin/outbox-events/failed`

Query parameters:

- `eventType`
- `topic`
- `aggregateId`
- `failedFrom`
- `failedTo`
- `page`, `size`, `sort` (Spring Data pagination)

Default page size is 20.

Response body is a Spring Data `Page` of summaries:

```json
{
  "content": [
    {
      "id": "11111111-2222-3333-4444-555555555555",
      "aggregateId": "user-123",
      "eventType": "UserAccountRegistered",
      "topic": "revocart.identity.user-registered",
      "retryCount": 5,
      "createdAt": "2026-12-15T10:00:00Z",
      "failedAt": "2026-12-15T10:05:00Z",
      "lastError": "Kafka send timed out"
    }
  ],
  "totalElements": 1,
  "totalPages": 1,
  "number": 0,
  "size": 20
}
```

The listing response does not include the event payload.

### Inspect a failed event

`GET /api/v1/admin/outbox-events/{eventId}`

Response:

```json
{
  "id": "11111111-2222-3333-4444-555555555555",
  "aggregateId": "user-123",
  "eventType": "UserAccountRegistered",
  "topic": "revocart.identity.user-registered",
  "payload": "{\"userId\":\"user-123\"}",
  "status": "FAILED",
  "retryCount": 5,
  "createdAt": "2026-12-15T10:00:00Z",
  "failedAt": "2026-12-15T10:05:00Z",
  "publishedAt": null,
  "nextRetryAt": null,
  "lastError": "Kafka send timed out"
}
```

Inspection never changes the event or its payload.

### Replay a failed event

`POST /api/v1/admin/outbox-events/{eventId}/replay`

Request:

```json
{
  "reason": "Kafka broker recovered"
}
```

The request body is optional.

Response:

```json
{
  "eventId": "11111111-2222-3333-4444-555555555555",
  "previousStatus": "FAILED",
  "newStatus": "PENDING",
  "outcome": "SUCCESS",
  "replayedAt": "2026-12-15T10:10:00Z"
}
```

Replay rules:

- The event must exist.
- The event status must be `FAILED`.
- `PENDING` and `PUBLISHED` events are rejected with `409 CONFLICT`.
- Unknown events are rejected with `404 NOT FOUND`.
- The original event ID, payload, aggregate ID, event type, and topic are preserved.
- `retry_count` is reset to 0.
- `next_retry_at` is cleared.
- `last_error` is cleared.
- `published_at` is cleared.
- `failed_at` is retained.
- Status becomes `PENDING`.

No new outbox event is created.

## Replay audit history

Replay operations are recorded in `outbox_replay_audit`.

Columns:

- `id`
- `outbox_event_id`
- `actor_id`
- `replayed_at`
- `previous_status`
- `new_status`
- `outcome`
- `reason`
- `correlation_id`

Indexes:

- `idx_outbox_replay_audit_event (outbox_event_id, replayed_at)`
- `idx_outbox_replay_audit_actor (actor_id, replayed_at)`

The replay state change and audit insert are committed in the same transaction. If either operation fails, both are rolled back.

The audit table does not store full event payloads or secrets.

## Concurrency protection

Replay uses PostgreSQL pessimistic locking:

- `findByIdForUpdate` uses `PESSIMISTIC_WRITE`.
- Two replay requests for the same event serialize on the row lock.
- The second request sees the updated status and is rejected as not replayable.
- Replay and relay processing cannot reset an event that has already been claimed.

Concurrent replay attempts produce a predictable `409 CONFLICT` response.

## Retry policy

Automatic retries:

- Controlled by `OutboxRelayScheduler`.
- Use exponential backoff with jitter.
- Stop after 5 attempts.
- Mark the event `FAILED`.

Administrative replay:

- Explicit administrator action.
- Resets `retry_count` to 0.
- Does not erase `failed_at`.
- Records separate audit history.
- Does not change the original event identity or payload.

## Duplicate delivery considerations

Kafka publishing and PostgreSQL updates are not one atomic transaction. A crash can cause duplicate delivery. Consumers must remain idempotent.

Replay intentionally reuses the original event ID. Consumers that use `processed_events` for idempotency continue to ignore already processed events.

## Authorization

Endpoints require the following permissions:

- `IDENTITY_OUTBOX_READ` for listing and inspection.
- `IDENTITY_OUTBOX_REPLAY` for replay.

Only `ADMIN` receives these permissions. `BUYER` does not receive them.

## Database migration

Migration: `V7__add_outbox_replay_audit_and_permissions.sql`

Changes:

- Creates `outbox_replay_audit`.
- Adds indexes on the audit table.
- Adds `idx_outbox_events_failed_lookup` on `outbox_events (status, failed_at, created_at)`.
- Seeds `IDENTITY_OUTBOX_READ` and `IDENTITY_OUTBOX_REPLAY`.
- Grants both permissions to `ADMIN`.

Previous migrations are not modified.

## Troubleshooting

- A `404` means the event ID does not exist.
- A `409` means the event is not currently `FAILED`.
- If replay succeeds but publishing fails, the event returns to the normal retry path.
- Inspect `last_error` after a failed replayed publish attempt.
- Check `outbox_replay_audit` for administrator, timestamp, reason, and outcome.

## Operational precautions

- Grant replay permission only to trusted administrators.
- Do not edit event payloads during recovery.
- Investigate the root cause before replaying many events.
- Replay can cause duplicate delivery if a consumer already processed the event; consumer idempotency protects against this.
- Do not bypass PostgreSQL locking or transactions.
