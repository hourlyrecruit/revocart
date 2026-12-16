# Kafka Transactional Outbox Retry (Identity Service)

This document describes the Phase 1 outbox retry behavior in `revocart-identity-service`.

## Scope

This behavior is implemented only in `revocart-identity-service`. Other services do not publish or consume Kafka events in this phase.

## Outbox retry lifecycle

1. A business transaction saves an `outbox_events` row with status `PENDING`.
2. `OutboxRelayScheduler` polls due `PENDING` rows in batches of 50.
3. A row is due when `next_retry_at` is `NULL` or is in the past.
4. The scheduler claims a batch by setting `next_retry_at` to a short claim time. This prevents two scheduler instances from publishing the same row at the same time.
5. The scheduler sends the event to Kafka outside the database transaction.
6. On success:
   - status becomes `PUBLISHED`
   - `published_at` is set
   - `next_retry_at` is cleared
   - `last_error` is cleared
   - `retry_count` is retained as delivery history
7. On failure:
   - `retry_count` is incremented
   - `last_error` stores a short, non-sensitive error description
   - status stays `PENDING` until the maximum attempt count is reached
   - `next_retry_at` is set using exponential backoff with jitter
8. After 5 failed attempts:
   - status becomes `FAILED`
   - `failed_at` is set
   - `next_retry_at` is cleared

## Backoff configuration

Configuration prefix: `revocart.identity.outbox`

| Property | Default | Description |
|---|---:|---|
| `relay-enabled` | `true` | Enables the outbox relay. |
| `poll-interval-ms` | `5000` | Delay between relay polls. |
| `batch-size` | `50` | Maximum rows claimed per poll. |
| `initial-retry-delay-ms` | `5000` | Delay after the first failed attempt. |
| `backoff-multiplier` | `2.0` | Multiplier for each later attempt. |
| `max-retry-delay-ms` | `300000` | Maximum delay before jitter. |
| `retry-jitter` | `0.2` | Random jitter fraction, from 0.0 to 1.0. |
| `max-attempts` | `5` | Attempts before an event becomes `FAILED`. |
| `claim-timeout-ms` | `300000` | Claim lease used for crash recovery. |

Expected delay before jitter:

| Attempt | Delay |
|---:|---:|
| 1 | 5 seconds |
| 2 | 10 seconds |
| 3 | 20 seconds |
| 4 | 40 seconds |
| 5 | 80 seconds |

The final delay is capped at `max-retry-delay-ms`. Jitter adds up to the configured fraction of the calculated delay.

## Database migration

Migration: `V6__add_outbox_retry_tracking.sql`

Added columns:

- `next_retry_at TIMESTAMPTZ`
- `last_error TEXT`
- `failed_at TIMESTAMPTZ`

Added index:

- `idx_outbox_events_pending_retry (status, next_retry_at, created_at)`

Existing rows keep their status. Existing `PENDING` rows have `NULL` `next_retry_at`, so they remain eligible for publishing.

## Duplicate delivery possibility

Kafka publishing and PostgreSQL updates are not one atomic transaction. A crash between Kafka send and database update can cause the same event to be published more than once.

Consumers must remain idempotent. The Identity Service consumer uses the `processed_events` table for this purpose.

## Phase 1.1 hardening

Claiming now uses PostgreSQL `FOR UPDATE SKIP LOCKED`. This lets multiple relay workers claim different rows without waiting for each other. Database locks are released before Kafka publishing starts.

`claimTimeoutMs` must be large enough for the configured batch size and the 3-second Kafka send timeout. The configuration validator rejects unsafe values.

## Operational handling of FAILED events

`FAILED` events are not retried automatically in this phase. Operators must inspect the `last_error` value and decide whether to correct the underlying issue. Replay tooling, dead-letter topics, and monitoring are intentionally not part of Phase 1.