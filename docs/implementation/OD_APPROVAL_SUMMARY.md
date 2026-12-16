# RevoCart Open Decisions — Approval Summary

**Document:** `docs/implementation/OD_APPROVAL_SUMMARY.md`
**Date:** 2026-12-16
**Status:** Analysis/documentation only. No source code, migration, API, or configuration changed. No decision is marked `APPROVED`.

## Decision table

| Decision | Affected modules | Recommended option (short) | Approval status |
|---|---|---|---|
| OD-01 | M08, M07, M09, M04, M10 | Remove online offer flow; face-to-face pricing only | RECOMMENDED |
| OD-02 | M08, M04, M09, storage | Enforce photo-only uploads + private S3 (staged) | RECOMMENDED |
| OD-03 | M09, M06, M07, M08, M01, M10 | Remove buyer inbox/read-unread; email/SMS delivery | RECOMMENDED |
| OD-04 | M01, gateway, all services | Super Admin as permission group (fallback: boolean flag) | RECOMMENDED |
| OD-05 | M01, all services, gateway | Permission groups + overrides + Redis cache | RECOMMENDED |
| OD-06 | M01, M09, gateway | TOTP (mandatory admin, optional buyer) + recovery codes + configurable password policy/lockout | RECOMMENDED |
| OD-07 | M07, M06, M05, M08, M10 | Full Razorpay integration via provider abstraction (staged) | RECOMMENDED |
| OD-08 | M04, M03, M05, M06, M08 | Direction approved; pending details remain configurable | RECOMMENDED |
| OD-09 | M04, M07, M08, M10 | Minimal offline supplier master + PO + payment recording | RECOMMENDED |
| OD-10 | M05, M06, M07, M08, M09, M10 | Phased: shipping zones/rates + courier tracking, then returns/warranty, then GST | RECOMMENDED |
| OD-11 | M03, M08 | Finalize admin config for existing media/homepage/recommendations; no ML, API-only | RECOMMENDED |
| OD-12 | All services, gateway, eureka, M03, M10 | Kafka identity-only first; add Config Server; remove unused ES; live reporting aggregation | RECOMMENDED |
| OD-13 | All services, gateway, CI/CD | Uniform error contract + idempotency + Failsafe/CI + observability stack | RECOMMENDED |

## Grouping

### Business decisions
- OD-01 (acquisition pricing)
- OD-02 (acquisition uploads)
- OD-03 (notifications exclusion)
- OD-09 (supplier data depth)
- OD-10 (shipping/courier/returns/warranty/GST)
- OD-11 (CMS/media/recommendations)

### Security decisions
- OD-04 (Super Admin privilege)
- OD-05 (permissions and caching)
- OD-06 (MFA/password/lockout)

### Inventory/payment decisions
- OD-07 (payments/refunds/COD)
- OD-08 (inventory/store/stock model, pending details)

### Integration decisions
- OD-01, OD-02, OD-03, OD-07, OD-09, OD-10, OD-11 (cross-service REST/Kafka boundaries)

### Architecture decisions
- OD-12 (Kafka/Config Server/ES/reporting)
- OD-13 (API/testing/CI/observability)

## Independent vs dependent decisions

### Can be approved independently
- OD-02 (uploads) — no upstream dependency.
- OD-09 (supplier depth) — no upstream dependency.
- OD-11 (CMS/media/recommendations) — depends only on OD-02 and OD-13 lightly.
- OD-13 (API/testing/CI/observability) — foundational; should be approved early.

### Depend on earlier decisions
- OD-04 depends on OD-05 (Super Admin needs permission-group decision).
- OD-06 depends on OD-05 and OD-03/OD-12 (delivery for reset OTP).
- OD-01 depends on OD-10 (collection/payment rules).
- OD-03 depends on OD-12 (delivery provider).
- OD-07 depends on OD-10 (GST linkage) and OD-13 (idempotency).
- OD-08 pending details depend on OD-03, OD-07, OD-10.
- OD-10 depends on OD-07 (refunds) and OD-08 (store serviceability).
- OD-12 depends on OD-05 and OD-13.

## Recommended approval order
1. OD-13 (foundational cross-cutting).
2. OD-05 (permissions).
3. OD-04 (Super Admin).
4. OD-06 (MFA/password/lockout).
5. OD-02 (uploads).
6. OD-09 (supplier depth).
7. OD-11 (CMS/media/recommendations).
8. OD-01 (acquisition pricing).
9. OD-03 (notifications exclusion).
10. OD-10 (shipping/courier/returns/GST).
11. OD-07 (payments/refunds/COD).
12. OD-08 pending details.
13. OD-12 (Kafka/Config Server/ES/reporting).

## Notes
- OD-08 direction is the only decision already approved (2026-12-16); pending details remain unresolved.
- No decision is marked `APPROVED` in this document.
- Recommendations are not approved business rules and require explicit user approval before implementation.
