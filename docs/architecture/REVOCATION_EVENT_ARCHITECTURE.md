# Revocation Event Architecture (Design)

Status: design only. The existing database-backed token validation remains the source of truth.

## Goals
- Notify gateway and services when a token or session is revoked.
- Keep `revoked_access_tokens` and `token_version` as the source of truth.
- Avoid reviving logged-out tokens during Redis recovery.

## Proposed flow
1. Identity service writes the revocation to the database first.
2. Identity service publishes a revocation event through the existing outbox table.
3. Consumers update their local Redis cache or in-memory cache.
4. Consumers still check the database or identity service if an event is missing.

## Delivery guarantees
- At-least-once delivery through the outbox relay.
- Consumers must be idempotent by JTI or user/tokenVersion.
- Duplicate events are ignored using the JTI or user/version pair.
- Out-of-order events are ignored when the stored version is newer.

## Retry and recovery
- Failed events retry with backoff and jitter.
- A failed consumer can rebuild state from the database.
- Periodic reconciliation scans recent revoked JTIs.

## Cache synchronization
- Redis remains a cache, not the source of truth.
- A cache miss or Redis restart falls back to the database.

## Decision
- This design is not implemented yet.
- The existing secure validation mechanism stays in place until this design is proven reliable.