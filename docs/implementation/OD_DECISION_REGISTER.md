# RevoCart Open Business Decisions — Decision Register

**Document:** `docs/implementation/OD_DECISION_REGISTER.md`
**Date:** 2026-12-16
**Status:** Analysis/documentation only. No source code, migration, API, or configuration changed. All runtime/build status remains `NOT VERIFIED`.
**Source of truth for OD definitions:** `docs/architecture/01-architecture-overview-and-service-reconciliation.md` §6 (deviations D-01..D-08) and §7 (open decisions OD-01..OD-13). Companion: `docs/traceability/REQUIREMENTS_TRACEABILITY.md`, `docs/implementation/PHASE_C_IMPLEMENTATION_BACKLOG.md`, `docs/audit/EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md`, module docs.

## Purpose

This register records all 13 unresolved decisions (OD-01 through OD-13) that block remaining approved backend work. Each decision lists its original definition, why it matters, realistic options, a recommended option with reasoning, exact implementation impact, dependencies, and approval status. Recommendations are not approved decisions. Approval status for every entry is `RECOMMENDED` unless explicitly marked otherwise. No decision is marked `APPROVED`.

## Summary table

| ID | Area | Original title (short) | Status | Approval |
|---|---|---|---|---|
| OD-01 | Acquisition pricing | Face-to-face pricing vs legacy online offer/accept flow | UNRESOLVED | RECOMMENDED |
| OD-02 | Acquisition uploads | Product-photos-only uploads and private S3 vs DOCUMENT/PDF + local FS | UNRESOLVED | RECOMMENDED |
| OD-03 | Notifications exclusion | Remove buyer notification inbox/read-unread or approve exception | UNRESOLVED | RECOMMENDED |
| OD-04 | Super Admin privilege | ADMIN privilege flag representation, grant/bootstrap, interaction with IDENTITY_PERM_MANAGE | UNRESOLVED | RECOMMENDED |
| OD-05 | Permissions & caching | Permission groups vs flat codes; cross-service enforcement; Redis cache; legacy seeds | UNRESOLVED | RECOMMENDED |
| OD-06 | MFA/password/lockout | MFA scope, recovery; password complexity/breach/history/expiry; failed-login lockout | UNRESOLVED | RECOMMENDED |
| OD-07 | Payments/refunds/COD | Razorpay flow/methods/webhooks/signatures; refunds/paid-cancel; reconciliation; idempotency; COD | UNRESOLVED | RECOMMENDED |
| OD-08 | Inventory/store/stock model | Direction approved and source-implemented; pending configurable details | PARTIALLY RESOLVED (direction approved) | RECOMMENDED |
| OD-09 | Supplier data depth | Minimum offline supplier master/PO/payment/reconciliation data and approvals | UNRESOLVED | RECOMMENDED |
| OD-10 | Shipping/courier/returns/warranty/GST | Zones/rates/subsidies/serviceability, courier providers/tracking, pickup vs delivery, returns/warranty, GST | UNRESOLVED | RECOMMENDED |
| OD-11 | CMS/media/recommendations | Homepage/campaign/CMS scope and media library; rule-based recommendation inputs/admin config | UNRESOLVED | RECOMMENDED |
| OD-12 | Kafka/Config Server/ES/reporting | Kafka scope/topics/schemas/outbox; Config Server/secrets; ES unused vs implemented; reporting aggregation | UNRESOLVED | RECOMMENDED |
| OD-13 | API/testing/CI/observability | Success/error envelope, validation ownership, idempotency; Failsafe/Testcontainers; CI/format; observability stack | PARTIALLY IMPLEMENTED (error envelope standardized; idempotency foundation in M05/M06) | RECOMMENDED |

---

## OD-01 — Acquisition pricing: face-to-face vs legacy online offer/accept

### A. Decision identification
- **Decision ID:** OD-01 (also linked to deviation D-02).
- **Original title:** Acquisition pricing.
- **Original description (from `01` §7):** "Remove/disable online buyer offer accept/decline and use face-to-face pricing, or approve an exception? Handle existing offer fields/statuses/endpoints/data accordingly."
- **Current status:** UNRESOLVED (OPEN BUSINESS DECISION).
- **Source document / section:** `docs/architecture/01-architecture-overview-and-service-reconciliation.md` §6 table D-02 and §7 table OD-01; `docs/audit/EXPANDED_REQUIREMENTS_PHASE_A_AUDIT.md` §5 OD-01; `docs/traceability/REQUIREMENTS_TRACEABILITY.md` §5 OD-01.
- **Affected modules:** M08 (operations), M07 (payments), M09 (notifications), M04 (inventory intake), M10 (reporting).

### B. Why it matters
The acquisition lifecycle, payment recording, collection gating, customer notifications, inventory intake trigger, and reporting all depend on the pricing model. Current code implements admin offer creation and buyer `offer/accept`/`offer/decline` with statuses `OFFER_MADE`, `CUSTOMER_ACCEPTED`, `OFFER_DECLINED` and fields `offer_amount`, `offer_notes`, `offer_made_at/by`, `offer_version`, customer decision fields; collection requires `CUSTOMER_ACCEPTED`. The approved requirement is face-to-face pricing with no online offer/counter-offer workflow. Until resolved, the state machine, collection gate, payment recording, and intake trigger cannot be finalized without risking data loss or breaking existing clients.

### C. Available options
- **Option A — Remove online offer flow entirely (recommended).** Delete/disable admin offer endpoints and buyer accept/decline endpoints; remove offer statuses from the state machine; collection gated by inspection completion + admin decision instead of `CUSTOMER_ACCEPTED`; pricing recorded only during in-person collection. Aligns with approved requirement.
  - Advantages: matches approved business model; removes conflict; simpler state machine.
  - Disadvantages: requires migration of existing offer data; breaking API change for any client using offer endpoints.
  - Security: reduces attack surface (no remote price acceptance); audit trail of in-person pricing must be added.
  - Migration: existing `OFFER_MADE`/`CUSTOMER_ACCEPTED`/`OFFER_DECLINED` rows need a defined transition (e.g., map to a neutral status or archive).
- **Option B — Keep online offer as an exception.** Retain endpoints/statuses/fields and document as approved exception.
  - Advantages: no migration; no breaking change.
  - Disadvantages: contradicts approved requirement; doubles maintenance; keeps conflict alive.
- **Option C — Hybrid: keep offer fields for audit only, disable endpoints.** Retain columns for historical data but remove live endpoints.
  - Advantages: preserves history.
  - Disadvantages: schema bloat; still needs a clear rule for historical rows.

### D. Recommended option
Option A, with a defined migration rule for existing offer rows (map `CUSTOMER_ACCEPTED` → a new `PRICED`/`COLLECTION_PENDING` status; archive `OFFER_MADE`/`OFFER_DECLINED` as historical). This matches the approved business model and removes the conflict. Option C's audit retention can be folded into Option A by keeping columns nullable/read-only.

### E. Exact implementation impact
- **Services:** M08 `SellingRequestService`, `AdminSellingRequestController`; M07 payment recording; M09 notifications; M04 intake trigger; M10 reporting.
- **Tables:** `selling_requests` (offer columns/status), status history table, messages/audit.
- **DTOs:** offer request/response DTOs; status enums.
- **Controllers:** admin offer endpoint, buyer offer/accept/decline endpoints.
- **Kafka:** acquisition pricing event (if Kafka rollout approved under OD-12).
- **Security:** admin-only pricing recording; buyer cannot accept/decline remotely.
- **Existing code to modify:** `SellingRequestService` online offer/accept/decline logic, collection gate check `CUSTOMER_ACCEPTED`.

### F. Dependencies
OD-10 (collection/payment rules), OD-13 (immutability/migration policy). Independent of OD-02/OD-03 for the pricing decision itself.

### G. Approval status
`RECOMMENDED` (not approved).

---

## OD-02 — Acquisition uploads: product photos only and private S3

### A. Decision identification
- **Decision ID:** OD-02 (linked to deviation D-01).
- **Original title:** Acquisition uploads.
- **Original description:** "Enforce product-photos-only uploads and private S3 storage; decide handling of current `DOCUMENT` attachment type and PDF content type, local files, access/privacy, scanning, retention."
- **Current status:** UNRESOLVED.
- **Source:** `01` §6 D-01, §7 OD-02; audit §5 OD-02; traceability §5 OD-02.
- **Affected modules:** M08, M04 (intake attachments), M09 (notifications), storage (MinIO/S3).

### B. Why it matters
Approved scope requires product photos only and private S3. Current code accepts `IMAGE`/`DOCUMENT` attachment types and JPEG/PNG/WebP/PDF, stored on local filesystem (`REVOCART_UPLOAD_DIR`). MinIO properties exist but no SDK. This affects upload validation, storage, access control (signed URLs), retention, and malware scanning. Until resolved, photo-only enforcement and private storage cannot be implemented without inventing policy.

### C. Available options
- **Option A — Enforce photo-only + private S3 (recommended).** Reject `DOCUMENT`/PDF; accept only JPEG/PNG/WebP; store in private S3/MinIO; serve via signed URLs with expiry; add size limits and (optionally) magic-byte validation. Migrate existing local files.
  - Advantages: matches approved requirement; better security/privacy.
  - Disadvantages: requires S3 SDK, migration of existing local uploads, signed-URL plumbing.
- **Option B — Keep local FS + accept documents (status quo).** Contradicts approved requirement; not viable as final.
- **Option C — Hybrid: photo-only but local FS.** Enforces photo-only but keeps local storage (simpler, but not private S3).

### D. Recommended option
Option A, implemented in two stages: (1) enforce photo-only validation immediately (low risk, no storage change), (2) migrate to private S3 with signed URLs. Magic-byte validation and malware scanning should be decided separately (OD-13).

### E. Exact implementation impact
- **Services:** M08 `AcquisitionUploadService`, `MediaContentService` (media library), storage client (proposed).
- **Tables:** `selling_request_attachments`, `media_assets`.
- **DTOs:** upload request/response; attachment type enum.
- **Controllers:** upload endpoints.
- **Security:** private buckets, signed URLs, ownership checks.
- **Migration:** move local files to S3; update `storage_key`.

### F. Dependencies
OD-11 (media library scope), OD-13 (validation/observability). Independent of OD-01.

### G. Approval status
`RECOMMENDED`.

---

## OD-03 — Notifications exclusion: buyer inbox/read-unread

### A. Decision identification
- **Decision ID:** OD-03 (linked to deviation D-03).
- **Original title:** Notifications exclusion.
- **Original description:** "Remove/deprecate buyer notification inbox/read/unread endpoints/columns, or approve an exception? Decide in-app vs email/SMS scope."
- **Current status:** UNRESOLVED.
- **Source:** `01` §6 D-03, §7 OD-03; audit §5 OD-03; traceability.
- **Affected modules:** M09, M06, M07, M08, M01 (OTP delivery), M10.

### B. Why it matters
Approved exclusions state no buyer notification inbox/read-unread. Current code exposes `GET /api/v1/notifications`, `/unread-count`, `PATCH /{id}/read`, `POST /read-all` with `is_read`/`read_at` columns. Email/SMS delivery is planned. Until resolved, notification delivery channels, templates, retries, escalation, and the buyer experience cannot be finalized; the inbox conflict blocks M09 and dependent modules.

### C. Available options
- **Option A — Remove buyer inbox/read-unread (recommended).** Delete buyer list/unread/mark-read/read-all endpoints and `is_read`/`read_at` columns; keep internal notification creation for audit/system use; deliver customer-facing notifications via email/SMS only.
  - Advantages: matches approved exclusion; reduces PII storage.
  - Disadvantages: breaking change for clients using inbox; loses in-app history for buyers.
- **Option B — Keep inbox as exception.** Retain endpoints/columns and document exception.
  - Advantages: no breaking change; preserves in-app history.
  - Disadvantages: contradicts approved exclusion.
- **Option C — Deprecate gradually.** Keep endpoints but mark deprecated; remove in next major version.

### D. Recommended option
Option A, with a documented migration (archive `is_read`/`read_at` data before column drop) and a clear email/SMS delivery scope defined under OD-12. If the business wants in-app history for admins only, keep admin-facing notification views.

### E. Exact implementation impact
- **Services:** M09 `NotificationService`, `NotificationController`, `NotificationDeliveryService`; M06/M07/M08 notification callers.
- **Tables:** `notifications` (remove `is_read`/`read_at` or keep for admin), templates, delivery logs (proposed).
- **DTOs:** notification response DTOs.
- **Controllers:** buyer notification endpoints removed.
- **Kafka:** notification delivery events (if approved under OD-12).
- **Security:** admin-only notification views.

### F. Dependencies
OD-12 (delivery provider/template architecture), OD-13 (error contract). Independent of OD-01.

### G. Approval status
`RECOMMENDED`.

---

## OD-04 — Super Admin privilege

### A. Decision identification
- **Decision ID:** OD-04.
- **Original title:** Super Admin privilege.
- **Original description:** "Define ADMIN privilege flag representation, grant/bootstrap rules, interaction with `IDENTITY_PERM_MANAGE`."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-04; audit §5 OD-04; traceability.
- **Affected modules:** M01, gateway, all services (admin authorization).

### B. Why it matters
Super Admin is an `ADMIN` privilege flag, not a separate role. It affects bootstrap, last-admin guards, permission management, and cross-service admin authorization. Without a defined representation, M01 cannot implement the flag, and downstream services cannot enforce "Super Admin only" operations.

### C. Available options
- **Option A — Boolean flag on user account (`is_super_admin`).** Simple column; JWT claim `isSuperAdmin`; bootstrap sets first admin as super admin; last-super-admin guard prevents removal.
  - Advantages: simple; easy to enforce in `@PreAuthorize`.
  - Disadvantages: boolean only; no granularity.
- **Option B — Permission-group based (`SUPER_ADMIN` group).** Super Admin is a permission group containing all permissions; more flexible.
  - Advantages: consistent with permission-group model (OD-05); extensible.
  - Disadvantages: depends on OD-05 resolution; more complex.
- **Option C — Hybrid: boolean flag + group.** Flag for quick checks, group for permission aggregation.

### D. Recommended option
Option B, contingent on OD-05 approving permission groups. If OD-05 rejects groups, fall back to Option A. The flag must interact with the existing `IDENTITY_PERM_MANAGE` last-admin guard: at least one active Super Admin must remain.

### E. Exact implementation impact
- **Services:** M01 `UserAccount`, `AuthServiceImpl`, `UserProfileService`, admin controllers, JWT claims.
- **Tables:** `user_accounts` (flag or group membership), `permission_groups`, `user_permission_groups`.
- **DTOs:** user response, bootstrap request.
- **Security:** `@PreAuthorize` for super-admin-only operations; gateway admin route may need finer rules.
- **Migration:** add column/group tables; backfill existing admin.

### F. Dependencies
OD-05 (permission groups). Blocks M01 expanded identity and cross-service admin authorization.

### G. Approval status
`RECOMMENDED`.

---

## OD-05 — Permissions and caching

### A. Decision identification
- **Decision ID:** OD-05.
- **Original title:** Permissions & caching.
- **Original description:** "Permission groups vs flat codes; cross-service permission enforcement and token refresh/invalidation; Redis key/TTL/eviction; legacy retired-module permission seeds."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-05; audit §5 OD-05; traceability.
- **Affected modules:** M01, all services, gateway.

### B. Why it matters
Current code uses flat permission codes enforced only on identity admin endpoints; other services check `hasRole('ADMIN')` only. JWT carries `permissions` claim but non-identity services do not enforce them. Redis is used for rate limiting but not permission caching. Until resolved, granular admin authorization, token revocation, and caching cannot be implemented consistently.

### C. Available options
- **Option A — Keep flat codes, enforce everywhere (minimal).** No groups; each service validates JWT `permissions` claim against required codes; cache in Redis with TTL.
  - Advantages: minimal change; no new tables.
  - Disadvantages: permission explosion; hard to manage; no grouping.
- **Option B — Permission groups + overrides + Redis cache (recommended).** Groups contain permissions; users assigned to groups; direct overrides (allow/deny); explicit deny precedence; effective permission = union(groups) + overrides with deny winning; cached in Redis with invalidation on change.
  - Advantages: scalable; matches approved scope; supports preview/impact analysis.
  - Disadvantages: more tables; cache invalidation complexity; cross-service token refresh needed.
- **Option C — Hybrid: groups in identity only, flat enforcement elsewhere.** Identity manages groups; other services still see flat codes via JWT.

### D. Recommended option
Option B. It matches the approved expanded scope (permission groups, Redis caching, explicit deny, preview/impact). Cross-service enforcement via JWT `permissions` claim plus a short TTL cache; token version bump on permission change to force re-login or refresh.

### E. Exact implementation impact
- **Services:** M01 (auth, user profile, admin permission APIs), all services (permission enforcement), gateway (route rules).
- **Tables:** `permission_groups`, `group_permissions`, `user_permission_groups`, `user_permission_overrides`, `processed`/cache keys.
- **DTOs:** group CRUD, override CRUD, effective permission preview, impact preview.
- **Controllers:** identity admin permission endpoints; cross-service `@PreAuthorize` with permission codes.
- **Redis:** cache keys `perm:{userId}`, TTL, invalidation on group/override change.
- **Kafka:** permission-changed event (optional, under OD-12).
- **Migration:** new tables; seed default groups; migrate legacy flat permissions.

### F. Dependencies
OD-04 (Super Admin), OD-06 (MFA affects login flow), OD-13 (idempotency/error contract). OD-05 blocks most M01 expanded work.

### G. Approval status
`RECOMMENDED`.

---

## OD-06 — MFA, password, and lockout

### A. Decision identification
- **Decision ID:** OD-06.
- **Original title:** MFA/password/lockout.
- **Original description:** "MFA scope (TOTP/WebAuthn/OTP), recovery; password complexity/breach policy; failed-login threshold/lock duration/unlock path."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-06; audit §5 OD-06; traceability.
- **Affected modules:** M01, M09 (OTP delivery), gateway (rate limits).

### B. Why it matters
Current password validation is length-only (8–128). No MFA, no failed-login lockout (`AdminLockoutGuard` protects last admin permission manager, not login). No password reset. No recovery codes. Approved scope requires MFA, password complexity/breach/history, lockout. Until resolved, identity security cannot be implemented without inventing policy.

### C. Available options
- **Option A — TOTP + recovery codes + configurable complexity (recommended).** TOTP (RFC 6238) for admins (mandatory) and buyers (optional); 10 single-use recovery codes; password policy: min 12 chars, upper/lower/digit/symbol, breach check via HaveIBeenPwned (k-anonymity), history of last 5, expiry 90 days (configurable); lockout after 5 failed attempts for 15 minutes, admin unlock.
  - Advantages: standard, well-understood, strong security.
  - Disadvantages: TOTP UX burden; breach-check external dependency; policy tuning needed.
- **Option B — Email/SMS OTP only.** Simpler but weaker (SIM swap risk); depends on OD-03/OD-12 delivery.
- **Option C — WebAuthn/passkeys.** Strongest but highest complexity; limited device support.

### D. Recommended option
Option A for admins (mandatory TOTP) and optional for buyers, with recovery codes. Password policy values (length, expiry, history count, lockout threshold/duration) should be configurable via properties, not hardcoded, so business can tune without code change. Breach check is optional and degradable.

### E. Exact implementation impact
- **Services:** M01 auth, user profile, admin unlock; M09 OTP/email delivery.
- **Tables:** `user_mfa_secrets`, `recovery_codes`, `password_history`, `login_attempts`/lockout columns on `user_accounts`.
- **DTOs:** MFA setup/verify, recovery code use, password reset request/confirm, unlock.
- **Controllers:** MFA endpoints, password reset endpoints, admin unlock.
- **Security:** rate limits on MFA/lockout endpoints; secure storage of TOTP secrets (encrypted at rest).
- **Migration:** new tables/columns; backfill lockout state.

### F. Dependencies
OD-05 (permission cache invalidation on lockout), OD-03/OD-12 (email/SMS delivery for reset OTP), OD-13 (error contract). Independent of OD-01/OD-02.

### G. Approval status
`RECOMMENDED`.

---

## OD-07 — Payments, refunds, and COD

### A. Decision identification
- **Decision ID:** OD-07 (linked to deviation D-07).
- **Original title:** Payments/refunds/COD.
- **Original description:** "Razorpay flow/methods/webhooks/signatures; refunds and paid-cancellation handling; reconciliation; idempotency key format/scope; COD eligibility/limits."
- **Current status:** UNRESOLVED (Razorpay SELECTED, integration PLANNED).
- **Source:** `01` §7 OD-07; audit §5 OD-07; traceability; `docs/audit/PAYMENT_GATEWAY_AUDIT.md`.
- **Affected modules:** M07, M06, M05, M08, M10.

### B. Why it matters
Payments are currently simulated (`SIM-...` references). Razorpay is selected but not integrated. Paid cancellation leaves payment `SUCCESS` with no refund. No webhooks/signature verification/refunds/reconciliation/COD/idempotency. This blocks M05/M06/M07/M08/M10 integration and financial consistency.

### C. Available options
- **Option A — Full Razorpay integration (recommended).** Razorpay Orders API for checkout, payment capture, webhooks with signature verification, refunds (full/partial), idempotency keys, reconciliation reports, COD handling with eligibility/limits.
  - Advantages: production-ready; matches SELECTED provider.
  - Disadvantages: requires credentials, webhook endpoint, PCI scope review, more code.
- **Option B — Keep simulated + add refund ledger only.** Lower effort but not production.
- **Option C — Defer Razorpay, implement refund/void abstraction.** Provider-agnostic interface; implement Razorpay later.

### D. Recommended option
Option A, with an internal payment-provider abstraction (interface) so the service is testable and provider-swappable. Implement in stages: (1) Razorpay order creation + webhook verification, (2) refunds + paid-cancellation consistency, (3) reconciliation + COD.

### E. Exact implementation impact
- **Services:** M07 `PaymentService`, `PaymentController`, `PaymentWebhookController`, `InternalRefundController`; M06 `OrderService` (paid cancel, refund coordination); M05 checkout; M08 payout recording; M10 finance reports.
- **Tables:** `purchase_payments` (add gateway fields, idempotency key), `payment_refunds`, `reconciliation_records`, `cod_orders`.
- **DTOs:** payment create/verify/refund, webhook payload.
- **Controllers:** webhook handler, refund endpoints.
- **Security:** webhook signature verification (HMAC), idempotency key validation.
- **Kafka:** payment status events (under OD-12).
- **Migration:** add columns/tables.

### F. Dependencies
OD-10 (GST/invoice linkage), OD-12 (Kafka events), OD-13 (idempotency/error contract). OD-07 blocks M05/M06/M07/M08/M10.

### G. Approval status
`RECOMMENDED`.

---

## OD-08 — Inventory/store/stock model

### A. Decision identification
- **Decision ID:** OD-08.
- **Original title:** Inventory/store/stock model.
- **Original description:** Direction approved on 2026-12-16 and implemented at source level; M04 is single stock authority; catalog stock removed; both serialized and quantity models; store-to-location mapping; reservations/expiry; quantity transfers; low-stock queries. Remaining configurable/pending details listed in §7.1.
- **Current status:** PARTIALLY RESOLVED (direction approved; pending details remain).
- **Source:** `01` §7 OD-08 and §7.1; audit; traceability; `docs/implementation/M04_AUTHORITATIVE_INVENTORY_IMPLEMENTATION_PLAN.md`.
- **Affected modules:** M04, M03, M05, M06, M08.

### B. Why it matters
OD-08 direction is approved and source-implemented (runtime NOT VERIFIED). Remaining pending details (TTL value, payment-failure/late-payment rules, store routing/serviceability, transfer approval, low-stock channels, non-seed backfill) are business decisions that still block M04/M05/M06/M08 completion.

### C. Available options (for pending details)
1. **Reservation TTL:** configurable property (default PT15M). Business must pick the approved value.
2. **Late payment after expiry:** (a) cancel order immediately, (b) grace window + re-reservation, (c) allow success after expiry with new reservation. Current code surfaces a reservation conflict rather than inventing a rule.
3. **Payment failure recovery:** (a) cancel order, (b) keep PENDING_PAYMENT, (c) retry reservation. Current M07 marks payment FAILED; order stays PENDING_PAYMENT; no auto-cancel.
4. **Store routing/serviceability at checkout:** M04 can filter by store; M05 has no approved store-selection/pincode rule.
5. **Transfer approval:** immediate COMPLETED vs multi-step approval.
6. **Low-stock notification recipients/channels:** thresholds and query exist; delivery blocked by OD-03.
7. **Non-seed backfill:** one-time import via admin stock API; no implicit migration.

### D. Recommended option
Keep all pending details configurable (properties) and default to the safest behavior (no auto-cancel, no auto-approve, no implicit backfill), with the business selecting final values. This avoids inventing rules while keeping the system runnable.

### E. Exact implementation impact
- **Services:** M04 `InventoryStockService`, `InventoryService`; M05 `CartCheckoutService`; M06 `OrderService`; M08 store master.
- **Tables:** inventory stock items, reservations, transfers, movements, product configs, warehouses.
- **DTOs:** reservation, transfer, threshold, availability.
- **Controllers:** internal availability/reservation, admin stock/transfer/threshold.
- **Jobs:** `ReservationExpiryJob`.
- **Security:** admin-only stock operations.

### F. Dependencies
OD-03 (low-stock channels), OD-07 (payment-failure rules), OD-10 (store serviceability), OD-13 (idempotency). OD-08 direction is already approved; pending details depend on the above.

### G. Approval status
`RECOMMENDED` (direction approved; pending details UNRESOLVED).

---

## OD-09 — Supplier data depth

### A. Decision identification
- **Decision ID:** OD-09.
- **Original title:** Supplier data depth.
- **Original description:** "Minimum offline supplier master/PO/payment/reconciliation data and approvals (no supplier portal)."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-09; audit §5 OD-09; traceability.
- **Affected modules:** M04, M07, M08, M10.

### B. Why it matters
Current code only stores `supplier_name` + optional invoice reference on `supplier_stock_receipts`. Supplier master, POs, supplier payments, reconciliation are planned. Until resolved, procurement depth, payment recording, and reporting cannot be finalized.

### C. Available options
- **Option A — Minimal supplier master + PO + payment recording (recommended).** Supplier entity (name, contact, address, tax id), purchase order (header + lines), goods receipt (partial), supplier payment recording, reconciliation report. No supplier portal/login.
  - Advantages: matches approved offline model; enough for audit.
  - Disadvantages: more tables; reconciliation complexity.
- **Option B — Keep name-only receipts (status quo).** Simple but no audit trail/PO.
- **Option C — Full ERP-lite procurement.** Overkill for single retailer.

### D. Recommended option
Option A. Keep it offline (admin-recorded only). Reuse the recently implemented M08 `SupplierProcurementService` pattern where applicable, but note M04 owns stock; M08 owns supplier master/POs/payments.

### E. Exact implementation impact
- **Services:** M08 `SupplierProcurementService` (already partially implemented), M04 intake, M07 supplier payments, M10 procurement reports.
- **Tables:** suppliers, purchase_orders, purchase_order_items, receipts, supplier_payments, reconciliation.
- **DTOs:** supplier/PO/receipt/payment DTOs.
- **Controllers:** supplier/PO/receipt/payment endpoints (already partially present in M08).
- **Security:** admin-only.

### F. Dependencies
OD-07 (payment reconciliation), OD-13 (API contract). Independent of OD-01/OD-02.

### G. Approval status
`RECOMMENDED`.

---

## OD-10 — Shipping, courier, returns, warranty, GST

### A. Decision identification
- **Decision ID:** OD-10.
- **Original title:** Shipping/courier/returns/warranty/GST.
- **Original description:** "Shipping zones/rates/subsidies/serviceability, courier providers and shipment tracking, pickup vs delivery, returns/refunds/warranty policy, GST rates/invoice numbering/reporting."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-10; audit §5 OD-10; traceability.
- **Affected modules:** M05, M06, M07, M08, M09, M10.

### B. Why it matters
Current code has flat shipping fee, single shipping address, statuses up to DELIVERED, no tax/invoice/return tables, courier placeholder. Approved scope adds delivery/pickup, zones/rates/subsidies/serviceability, courier integration, returns/warranty, GST invoices/credit notes. This is a large cross-cutting decision.

### C. Available options
- **Option A — Phased: shipping zones/rates + pickup/delivery + courier tracking first, then returns/warranty, then GST.** Implement in stages with clear contracts.
  - Advantages: incremental; reduces risk.
  - Disadvantages: longer timeline.
- **Option B — All at once.** High risk, large scope.
- **Option C — Minimal: keep flat fee, add GST only.** Insufficient for approved scope.

### D. Recommended option
Option A. Reuse the M08 `CourierService` (provider/region/selection/tracking) already implemented; add shipping zone/rate tables in M05/M06; returns/warranty in M09/M06; GST invoices in M06 (already partially implemented).

### E. Exact implementation impact
- **Services:** M05 (shipping quotes, pickup), M06 (fulfillment, shipments, returns, invoices), M08 (courier providers — done), M09 (returns/warranty — partially done), M10 (GST reports).
- **Tables:** shipping_zones, shipping_rates, shipments, tracking_events, returns, return_items, warranties, gst_invoices, credit_notes.
- **DTOs:** shipping quote, shipment, tracking, return, warranty, invoice.
- **Controllers:** fulfillment, shipment, tracking webhook, returns, warranty, invoice.
- **Security:** admin-only for config; buyer ownership for returns.
- **Kafka:** shipment/tracking/return events (under OD-12).

### F. Dependencies
OD-07 (refunds), OD-08 (store serviceability), OD-12 (Kafka). OD-10 blocks M05/M06/M08/M09/M10.

### G. Approval status
`RECOMMENDED`.

---

## OD-11 — CMS, media, and recommendations

### A. Decision identification
- **Decision ID:** OD-11.
- **Original title:** CMS/media/recommendations.
- **Original description:** "Homepage/campaign/CMS scope and media library; rule-based recommendation inputs/admin configuration (no ML, no Admin UI exception remains exclusion)."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-11; audit §5 OD-11; traceability.
- **Affected modules:** M03, M08.

### B. Why it matters
M03 V5 migration and `CatalogExtService` already implement attributes, variants, media, extended search filters, and rule-based recommendations. M08 V5 implements media library, banners, campaigns, homepage sections. OD-11 decides the final scope (homepage/campaign/CMS, recommendation rule inputs/admin config). Until resolved, the already-implemented features' scope and admin configuration cannot be finalized.

### C. Available options
- **Option A — Keep current scope, finalize admin config (recommended).** Retain media library, banners, campaigns, homepage sections, rule-based recommendations; define admin configuration inputs and approval workflow; no ML; no Admin UI in repo (API-only).
  - Advantages: builds on existing implementation; minimal new work.
  - Disadvantages: admin config rules need definition.
- **Option B — Expand to full CMS.** More scope; higher risk.
- **Option C — Reduce scope (media + recommendations only).** Drops homepage/campaigns.

### D. Recommended option
Option A. Finalize the admin configuration contract (rule inputs, placement, activation scheduling) and document it; no ML; API-only admin (no UI in repo).

### E. Exact implementation impact
- **Services:** M03 `CatalogExtService`, M08 `MediaContentService`.
- **Tables:** attributes, attribute_values, variants, product_media, recommendation_rules, media_assets, banners, campaigns, homepage_sections, homepage_items.
- **DTOs:** attribute/variant/media/recommendation rule DTOs, homepage DTOs.
- **Controllers:** `CatalogExtController`, `MediaContentController`.
- **Security:** admin-only config; public homepage/media content.

### F. Dependencies
OD-02 (media storage), OD-13 (API contract). Largely independent.

### G. Approval status
`RECOMMENDED`.

---

## OD-12 — Kafka, Config Server, Elasticsearch, reporting

### A. Decision identification
- **Decision ID:** OD-12 (linked to deviations D-04, D-05, D-08).
- **Original title:** Kafka/Config Server/ES/reporting.
- **Original description:** "Kafka domain event scope/topics/schemas/outbox rollout; Config Server backend/secrets; Elasticsearch unused vs implemented; reporting live aggregation vs read models and startup fix."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-12; audit §5 OD-12; traceability.
- **Affected modules:** All services, gateway, eureka, reporting, M03 (ES).

### B. Why it matters
Kafka is configured in all 9 services but used only in identity. Config Server absent. Elasticsearch unused (catalog health 503). Reporting aggregation model undecided (live vs read models). These are architecture decisions that affect every service.

### C. Available options
- **Kafka:**
  - Option A — Keep Kafka identity-only (recommended for now). Use events only where async adds value; avoid Kafka for synchronous operations.
  - Option B — Full domain event rollout across all services with outbox, idempotent consumers, DLT.
  - Option C — Remove Kafka from unused services.
- **Config Server:**
  - Option A — Add Spring Cloud Config Server (recommended for production).
  - Option B — Keep local YAML (current).
- **Elasticsearch:**
  - Option A — Implement search projection in ES (recommended if catalog search scale requires it).
  - Option B — Remove ES dependency, use PostgreSQL full-text.
- **Reporting:**
  - Option A — Keep live aggregation with resilience (recommended, minimal change).
  - Option B — Event-driven read models (higher complexity).

### D. Recommended option
Kafka: Option A first (identity-only), then selectively add events for orders/inventory/payments/procurement/acquisition/returns/warranty/notifications/reporting where async clearly helps, following identity's proven outbox pattern. Config Server: Option A for production. ES: Option B unless scale demands (remove unused dependency to fix health). Reporting: Option A (live aggregation + resilience) unless scale demands read models.

### E. Exact implementation impact
- **Kafka:** outbox tables, entities, repos, schedulers, producers, consumers, DLT topics per service (proposed, following identity pattern).
- **Config Server:** new module, client imports, secrets backend.
- **ES:** remove dependency or implement projection; fix catalog health.
- **Reporting:** resilience (timeouts/retries/circuit breakers), optional read models.
- **Security:** service-to-service auth (OD-05/D-05).

### F. Dependencies
OD-05 (service-to-service auth), OD-13 (observability). OD-12 is itself an architecture decision that gates Kafka rollout.

### G. Approval status
`RECOMMENDED`.

---

## OD-13 — API, testing, CI, observability

### A. Decision identification
- **Decision ID:** OD-13.
- **Original title:** API/testing/CI/observability.
- **Original description:** "Standard success envelope/error contract, validation ownership, idempotency; Failsafe/Testcontainers rollout and cross-service tests; GitHub Actions/branch protection/format; Prometheus/Grafana/OTel/JSON logging stack."
- **Current status:** UNRESOLVED.
- **Source:** `01` §7 OD-13; audit §5 OD-13; traceability.
- **Affected modules:** All services, gateway, CI/CD.

### B. Why it matters
Current error handling is inconsistent (historical 500 defects). No general idempotency. No CI. No Prometheus registry. No OTel/JSON logging. No Failsafe rollout beyond identity. These are cross-cutting and affect every API.

### C. Available options
- **API contract:**
  - Option A — Uniform success/error envelope (recommended).
  - Option B — Keep current mixed contract.
- **Idempotency:**
  - Option A — Idempotency-Key header + DB table (recommended).
  - Option B — None.
- **Testing/CI:**
  - Option A — Failsafe rollout + GitHub Actions + JaCoCo + Google Java Format (recommended).
  - Option B — Status quo.
- **Observability:**
  - Option A — Prometheus registry + Grafana + OTel + JSON logging (recommended).
  - Option B — Actuator only (current).

### D. Recommended option
Option A for all four. Implement incrementally: error contract first, then idempotency, then CI, then observability stack.

### E. Exact implementation impact
- **All services:** error handler, idempotency filter/store, actuator/metrics config.
- **CI:** `.github/workflows`, branch protection (repo settings).
- **Formatting:** Spotless/Google Java Format plugin.
- **Observability:** micrometer-registry-prometheus, OTel agent, JSON log encoder.
- **Security:** CORS least privilege, trusted proxy/XFF, TLS.

### F. Dependencies
OD-05 (service-to-service auth), OD-12 (Kafka events). OD-13 is foundational and should be resolved early.

### G. Approval status
`RECOMMENDED`.

---

## Cross-decision consistency review

### Conflicts
- OD-01 vs OD-07: collection/payment recording depends on pricing model; resolve OD-01 first.
- OD-03 vs OD-06: MFA reset delivery depends on notification channel decision (OD-03/OD-12).
- OD-05 vs OD-04: Super Admin representation depends on permission-group decision.
- OD-08 pending details vs OD-07/OD-10: payment-failure rules and store serviceability.
- OD-12 vs OD-13: Kafka rollout needs idempotency/error contract (OD-13) and service-to-service auth (OD-05/D-05).

### Circular dependencies
- OD-05 ↔ OD-04 (Super Admin needs groups; groups need Super Admin for bootstrap).
- OD-03 ↔ OD-12 (notification delivery needs provider decision).
- OD-07 ↔ OD-10 (refunds need GST/invoice linkage).

### Duplicate ownership
- Supplier master: M08 (implemented `SupplierProcurementService`) vs M04 (stock intake). M08 owns supplier master/POs/payments; M04 owns stock. Keep boundary.
- Media library: M08 owns media/homepage; M03 owns product media. Keep boundary.

### Unclear service boundaries
- Store serviceability: M08 owns store master; M04 owns inventory locations. M05 needs a serviceability contract (not yet defined).
- Reporting: M10 reads stats; ownership of aggregation model undecided (OD-12).

### Conflicting state transitions
- Acquisition: `VISIT_RESCHEDULED` has no incoming transition (OD-01 affects this).
- Payment: paid cancellation leaves payment SUCCESS (OD-07).
- Reservation: payment failure leaves order PENDING_PAYMENT with no auto-cancel (OD-08 pending).

### Data ownership violations
- None identified beyond existing (catalog stock removed; M04 sole authority). Keep M04 as sole stock authority.

### REST/Kafka responsibility conflicts
- Kafka must not replace synchronous REST where a response is needed (checkout, payment confirmation). Kafka is supplementary.

### Security policy conflicts
- Shared static internal token (D-05) vs stronger service-to-service auth (OD-05/OD-12).
- Ephemeral JWT key fallback vs production fail-fast (OD-12/OD-13).

### Financial consistency risks
- Paid cancellation without refund (OD-07).
- Payment failure without reservation release (OD-08 pending).
- Supplier payment reconciliation (OD-09).

### Dependency graph (resolution order)
1. OD-13 (API/testing/CI/observability) — foundational cross-cutting.
2. OD-05 (permissions/caching) — gates M01 expanded identity and cross-service auth.
3. OD-04 (Super Admin) — depends on OD-05.
4. OD-06 (MFA/password/lockout) — depends on OD-05 and delivery (OD-03/OD-12).
5. OD-02 (uploads) — independent; can proceed early.
6. OD-01 (acquisition pricing) — gates M08 completion; depends on OD-10.
7. OD-03 (notifications exclusion) — gates M09; depends on OD-12 delivery.
8. OD-09 (supplier depth) — independent; can proceed early.
9. OD-10 (shipping/courier/returns/GST) — gates M05/M06/M08/M09/M10.
10. OD-07 (payments/refunds/COD) — depends on OD-10 (GST) and OD-13 (idempotency).
11. OD-08 pending details — depends on OD-03/OD-07/OD-10.
12. OD-11 (CMS/media/recommendations) — depends on OD-02/OD-13.
13. OD-12 (Kafka/Config Server/ES/reporting) — depends on OD-05/OD-13.

## Notes
- OD-08 direction is the only decision already approved (2026-12-16); its pending details remain UNRESOLVED.
- No decision is marked APPROVED in this register.
- Recommendations are not approved business rules.
