# Module 08 - Operations: Stores, Appointments & Used-Mobile Acquisition

**Service:** `services/revocart-operations-service` (`revocart-operations-service`, port `8088`)
**Database:** `revocart_operations`
**Status:** `PARTIALLY IMPLEMENTED` — implemented finalized-model source baseline (uncommitted) reconciled against expanded approved operations/acquisition scope. Stores/appointments/acquisition lifecycle/inspection/collection/in-person payment recording/inventory intake exist; **product-photos-only uploads + private S3**, **face-to-face pricing with no online offer**, **immutable completed records**, and **in-app-only notifications vs email/SMS** are conflict/gap areas (`OPEN BUSINESS DECISION`/`PLANNED`).
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Operations ERD](../architecture/05-service-erds.md#7-m08-operations--revocart_operations) · [Acquisition Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#4-used-mobile-acquisition-submission-inspection-offer-conflict-payment-and-inventory-intake) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Own RevoCart stores, store slots, and appointments (home visit or store visit) (`IMPLEMENTED`).
- Own the **in-app customer used-mobile acquisition workflow**: selling requests, lifecycle/status history, customer communication/messages, protected attachments, inspection records, collection, payment coordination, customer notifications, audit trail, acquisition stats (`IMPLEMENTED` baseline, with documented conflicts below).
- Orchestrate appointments for selling requests through its own `AppointmentService` (reschedule/status changes update selling request and notify customer) (`IMPLEMENTED`).
- Call inventory internal API to create physical device intake only when a selling request reaches `COMPLETED`; call payment internal API to record selling payout outcomes; call notification internal API for customer notifications (`IMPLEMENTED` sync REST, no timeouts/retries).
- No agent portal or agent assignment; all operations are ADMIN-managed (`IMPLEMENTED` model). Repair/workforce functionality is **not implemented** (`PLANNED`; gateway routes `/api/v1/repairs/**`, `/api/v1/admin/workforce/**` are `CONFIGURED ONLY` placeholders; legacy permission seeds exist in identity).

---

## 2. Acquisition Scope: Approved Rules vs Current Implementation

**Approved expanded scope (non-negotiable business rules):**

1. `BUYER` submits selling request with **product photos only** (no supporting documents/invoices/identity documents as buyer uploads) and device details, choosing home visit or store visit.
2. `ADMIN` reviews/contacts/schedules appointment (home or store visit).
3. **Mandatory physical inspection** at visit/store.
4. **Face-to-face pricing** — there must be **no online offer/counter-offer workflow**.
5. **In-person payment recording** at/after collection.
6. Completed acquisition records must be **immutable**.
7. Photos stored in private S3-compatible storage (`PLANNED`).

**Current implementation status and conflicts:**

- **Online offer conflict (`OPEN BUSINESS DECISION` D-02/OD-01):** current code still implements `POST /api/v1/admin/selling-requests/{id}/offer`, buyer `POST /{id}/offer/accept`, `POST /{id}/offer/decline`, and statuses `OFFER_MADE`/`CUSTOMER_ACCEPTED`/`OFFER_DECLINED`, plus offer columns (`offer_amount`, `offer_notes`, `offer_made_at/by`, `offer_version`, `customer_decision...`) and customer detail `offer`. This conflicts with approved face-to-face pricing/no online offer. Not changed by this documentation pass.
- **Upload conflict (`OPEN BUSINESS DECISION` D-01/OD-02):** approved scope is **product photos only**; current code accepts attachment type `IMAGE` or `DOCUMENT` (DB check `attachment_type IN ('IMAGE','DOCUMENT')`) and content types `image/jpeg`, `image/png`, `image/webp`, **`application/pdf`**, max 10MB file / 25MB request, stored on local filesystem (`REVOCART_UPLOAD_DIR` default `./data/uploads/acquisition`) with random filename and DB metadata. **Do not treat documents/invoices/identity documents as required buyer uploads.** MinIO/S3 SDK is absent; private S3 is `PLANNED`.
- **Immutability gap:** DB append-only trigger exists only for identity audit logs; `selling_requests` and its history/messages/attachments/audit tables have no immutability trigger/constraint preventing updates/deletes after `COMPLETED` (`OPEN BUSINESS DECISION` OD-13/OD-01).
- **Notification delivery gap:** customer notifications use in-app notification records only via internal API; email/SMS/templates/logs/retries/escalation are `PLANNED` (`OPEN BUSINESS DECISION` OD-03/OD-12).
- **Pricing/payment mechanism:** current payment recording via M07 is direct-recorded (`RC-SPAY-...`, outcomes COMPLETED/FAILED, methods BANK_TRANSFER/UPI/CASH/CHEQUE), not real payout transfer; approved "in-person payment recording" aligns with recording semantics but payout integration/tax/KYC remains `PLANNED` (OD-07).

---

## 3. Acquisition State Machine (`AcquisitionStatus`)

State/transition details, including Mermaid diagram and notes, are maintained in [Architecture 03 §2.1](../architecture/03-data-events-and-distributed-workflows.md#21-acquisition-lifecycle-acquisitionstatus-m08--implemented-baseline-with-conflict).

Summary of verified behavior:

- Happy/current path: `SUBMITTED -> UNDER_REVIEW -> CONTACT_PENDING/CONTACTED -> VISIT_SCHEDULED -> INSPECTION_IN_PROGRESS -> INSPECTION_COMPLETED -> OFFER_MADE -> CUSTOMER_ACCEPTED -> DEVICE_COLLECTED -> PAYMENT_PENDING -> PAYMENT_COMPLETED -> COMPLETED`.
- Other states: `REJECTED`, `CUSTOMER_CANCELLED`, `CUSTOMER_UNAVAILABLE`, `VISIT_RESCHEDULED`, `OFFER_DECLINED`, `INSPECTION_FAILED`, `PAYMENT_FAILED` (`PAYMENT_FAILED` can retry to `PAYMENT_PENDING` or become `CUSTOMER_UNAVAILABLE`). Terminal states have no outgoing transitions.
- Customer cancellation via `POST /api/v1/selling-requests/{id}/cancel` allowed only pre-collection per `AcquisitionStatus.canCustomerCancel` (`SUBMITTED`, `UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `VISIT_SCHEDULED`, `INSPECTION_IN_PROGRESS`, `INSPECTION_COMPLETED`, `OFFER_MADE`); admin generic `POST /{id}/status` is restricted to `GENERIC_ADMIN_TARGETS` (`UNDER_REVIEW`, `CONTACT_PENDING`, `CONTACTED`, `CUSTOMER_UNAVAILABLE`, `REJECTED`, `CUSTOMER_CANCELLED`, `INSPECTION_FAILED`, `COMPLETED`) and validates the transition map. `COMPLETED` is reachable via generic endpoint only from `PAYMENT_COMPLETED` and also triggers inventory intake. `VISIT_RESCHEDULED` exists in the status map but has no incoming transition; reschedule endpoints keep `VISIT_SCHEDULED`.
- `makeOffer` requires `INSPECTION_COMPLETED` (or revises while `OFFER_MADE`); buyer accept/decline requires `OFFER_MADE`.
- `collect` requires `CUSTOMER_ACCEPTED`; payment initiate requires `DEVICE_COLLECTED` or `PAYMENT_FAILED`; payment record requires `PAYMENT_PENDING`, calls payment internal API, transitions to `PAYMENT_COMPLETED` or `PAYMENT_FAILED`.
- On `COMPLETED`, `SellingRequestService` calls inventory `POST /internal/v1/inventory/acquired-devices` inside its transaction; if intake fails completion rolls back. Inventory intake is idempotent by `selling_request_id`.
- Every status transition inserts `selling_request_status_history` (separate customer-visible description/internal note) and relevant `selling_request_audit_logs`; messages have `CUSTOMER`/`INTERNAL` visibility.

---

## 4. Implemented APIs

### Customer (`ROLE_BUYER`, controller `@PreAuthorize("hasRole('BUYER')")`, own requests only)
- `GET /api/v1/selling-requests` — list own requests (status/query/pagination)
- `POST /api/v1/selling-requests` — submit selling request (device details, condition checklist, visit preference/address/contact, preferred date/time; photos uploaded separately via attachments endpoint)
- `GET /api/v1/selling-requests/{id}` — own detail/timeline/messages/attachments/offer
- `POST /api/v1/selling-requests/{id}/offer/accept`, `POST /{id}/offer/decline` — current online offer response (**conflict OD-01; planned removal/disable decision**)
- `POST /api/v1/selling-requests/{id}/cancel` — cancel eligible own pre-collection request
- `POST /api/v1/selling-requests/{id}/attachments` (multipart, field `file`/`type` as controller expects) — current accepts photo/document metadata; **approved product-photos-only requirement conflict**
- `GET /api/v1/selling-requests/{id}/attachments/{attachmentId}/download` — authenticated owner download from local storage

Cross-customer access returns not-found; `ADMIN` is blocked on customer controllers by `@PreAuthorize("hasRole('BUYER')")`.

### Admin selling requests (`ROLE_ADMIN`, `/api/v1/admin/selling-requests`)
- `GET` list/filter; `GET /{id}` detail (full admin detail includes messages/attachments/history/audit/offer)
- `POST /{id}/status` — generic status transitions (restricted targets)
- `POST /{id}/notes` — update internal notes/customer visible message
- `POST /{id}/messages` — add customer-visible or internal message
- `POST /{id}/schedule` — schedule visit (creates/updates appointment via `AppointmentService`)
- `POST /{id}/inspection/start`, `POST /{id}/inspection/complete` — inspection lifecycle/result/findings/tests/photos
- `POST /{id}/offer` — current online offer creation/revision (**conflict OD-01**)
- `POST /{id}/collect` — record collection receipt/notes
- `POST /{id}/payment/initiate`, `POST /{id}/payment/record` — recording flow with M07 internal selling payment
- `POST /{id}/attachments`, `GET /{id}/attachments/{attachmentId}/download` — ADMIN upload/download

### Admin appointments & stores
- Appointments (`/api/v1/admin/appointments`, `ROLE_ADMIN`): `GET` list/filter, `GET /{id}`, `PATCH /{id}/reschedule`, `PATCH /{id}/status`; orchestrates `SellingRequestService.appointmentRescheduledInternal` / `appointmentStatusInternal`.
- Stores (`/api/v1/admin/stores`, `ROLE_ADMIN`): `GET`, `GET /{id}`, `POST`, `PUT /{id}`.
- Public stores (`/api/v1/stores`, anonymous GET): `GET` list (`city` filter), `GET /{id}`, `GET /{id}/slots`.

### Internal (`/internal/v1`, `X-Internal-Token` constant-time)
- Selling requests: `GET /selling-requests/stats`, `GET /selling-requests/{id}`
- Appointments/stores: `POST /appointments` (upsert), `GET /appointments/by-request/{sellingRequestId}`, `GET /appointments/stats`, `GET /stores/{id}`, `GET /stores/{id}/slots`

**Gateway placeholders:** `/api/v1/repairs/**`, `/api/v1/admin/workforce/**` routed but no controllers (`CONFIGURED ONLY`; prior audit returned downstream 500).

---

## 5. Data Model, Protected Uploads & Integrations

### Data Model (8 tables across V2–V4)
- `stores` (3 seeded: Mumbai Andheri `RC-MUM-ANH`, Bengaluru Indiranagar `RC-BLR-IND`, Delhi Connaught Place `RC-DEL-CP`; address/contact/working days/slot config/max bookings/lat-long/active)
- `appointments` (unique `selling_request_id`, customer id, optional store FK for `STORE_VISIT` check, visit type, scheduled start/end check, status `SCHEDULED/COMPLETED/CANCELLED/MISSED`, address, notes, reschedule count, cancellation reason, created_by, V3 labels `selling_request_reference`/`customer_name`/`customer_phone`, updated_by)
- `appointment_history` (event, previous/new start/store, reason, actor/role, occurred_at)
- `selling_requests` (all request/device/visit/contact/offer/inspection/collection/rejection/cancellation fields; check store required for STORE_VISIT)
- `selling_request_status_history` (from/to status, customer-visible description NOT NULL, internal note, actor id/role)
- `selling_request_messages` (author id/role, visibility `CUSTOMER`/`INTERNAL`, message)
- `selling_request_attachments` (uploader id/role, `attachment_type IN ('IMAGE','DOCUMENT')`, original filename, content type, size > 0, unique `storage_key`, created_at)
- `selling_request_audit_logs` (action, actor id/role, details, created_at)
- Full columns/relationships: [Operations ERD](../architecture/05-service-erds.md#7-m08-operations--revocart_operations). No `selling_request_status_history` trigger/immutability.

### Protected Uploads (`PARTIALLY IMPLEMENTED` / conflict)
- Stored under `${REVOCART_UPLOAD_DIR:./data/uploads/acquisition}` with random storage filenames; metadata in `selling_request_attachments`.
- Auth/ownership enforced on upload/download; multipart config max 10MB file / 25MB request; service enforces 10MB and JPEG/PNG/WebP/PDF content types, attachment type `IMAGE` or `DOCUMENT`.
- **Approved product-photos-only rule conflict (OD-02):** service accepts `DOCUMENT`/PDF and local storage; private S3 + product-photos-only enforcement is `PLANNED`/`OPEN BUSINESS DECISION`. MinIO properties exist in YAML (`revocart.storage.*`) but no MinIO SDK dependency/use. Content scanning/retention open.

### Integrations
- Inventory `POST /internal/v1/inventory/acquired-devices` on COMPLETED (sync inside transaction; failure rolls back; idempotent by `sellingRequestId`).
- Payment `POST /internal/v1/selling-payments` on payment record; `GET /internal/v1/selling-payments` for internal query.
- Notification `POST /internal/v1/notifications` at submission/status/message/visit/inspection/offer/collection/payment milestones (in-app only).
- Internal `RestClient` clients use base URLs (`REVOCART_INVENTORY_URL`, `REVOCART_PAYMENT_URL`, `REVOCART_SUPPORT_URL` for notification URL); shared `X-Internal-Token`; no timeouts/retries/circuit breakers.

---

## 6. Limitations / Open Business Decisions

- **OD-01 (`OPEN BUSINESS DECISION`):** remove/disable online offer/accept/decline endpoints/statuses/fields and adopt face-to-face pricing, or approve exception; decide handling of existing offer data, status names, generic transition rules and UI/client compatibility.
- **OD-02 (`OPEN BUSINESS DECISION`):** enforce product-photos-only uploads, decide `DOCUMENT` attachment type/PDF handling, migrate local files to private S3, define encryption/access URLs, malware scanning and retention. Do not present documents/invoices/identity docs as required buyer uploads.
- **OD-03 / OD-12 (`OPEN BUSINESS DECISION`):** notification delivery channels/templates/logs/retries/escalation; current customer notifications are in-app rows only.
- **OD-07 (`OPEN BUSINESS DECISION`):** payout timing/eligibility, KYC/tax collection, collection proof requirements, real payout provider/bank/UPI integration vs direct recording; supplier payment reconciliation.
- **OD-08 (inventory direction approved; booking/serviceability still open):** M04 now owns inventory locations and maps them to M08 store IDs via `warehouses.store_id` (source implemented, runtime `NOT VERIFIED`). M08 remains the store master. Booking/slot race conditions, store serviceability and slot-capacity locking remain open and were not changed.
- **OD-10 (`OPEN BUSINESS DECISION`):** home-visit address/serviceability rules, appointment cancellation/no-show policies.
- **OD-13 (`OPEN BUSINESS DECISION`):** immutable completed acquisition records; synchronous completion->inventory call compensation/outbox; internal call resilience; tests/CI (historical 12 tests; fresh execution **`NOT VERIFIED`**); repair/workforce implementation status (`PLANNED`).
- Prior audit clarification (2026-12-15, historical): selling payouts are direct payment recording (`RC-SPAY-...`), not real bank/UPI transfers; Kafka is configuration-only in this service (business flow uses synchronous internal REST calls without configured timeouts/retries).

---

## 7. Continuation Implementation — 2026-12-16 (source only, `NOT VERIFIED`)

- **Supplier procurement (`IMPLEMENTED` source):** M08 `V5__procurement_content_shipping_checklists.sql` adds suppliers, purchase orders/items, receipts/items, supplier payments. `SupplierProcurementService` + `SupplierProcurementController` provide supplier CRUD/status/history, PO lifecycle, partial receipts with idempotency and M04 supplier-stock integration, payments/reconciliation, reports, and internal procurement stats. Suppliers remain business records, not users.
- **Media library/homepage (`IMPLEMENTED` source):** `MediaContentService` + `MediaContentController` provide image media upload/metadata/category/visibility, controlled private content access, reference-protected deletion, banners, campaigns, repeated homepage sections/items, display ordering, scheduling and activation logic, and public homepage/banner/campaign endpoints. Files continue to use the existing local upload storage directory; MinIO/S3 SDK migration remains open.
- **Courier management (`IMPLEMENTED` source except live polling):** `CourierService` + `CourierController` provide provider configuration/activation, env-referenced credentials, region cost/ETA rules, preferred/rule/admin-override selection, manual and token-verified webhook tracking history. Live automatic provider polling remains blocked on provider API contract and credentials.
- **Inspection checklists (`IMPLEMENTED` source):** `InspectionChecklistService` + `InspectionChecklistController` provide category checklists, dynamic questions/response types, versioning, activation, inspection recording with preserved checklist version, and PASSED/FAILED/NEEDS_FURTHER_REVIEW outcomes.
- **Photo-only uploads (`IMPLEMENTED` source):** `AcquisitionUploadService` accepts only JPEG/PNG/WebP images; `SellingRequestService.uploadAttachment` accepts only `IMAGE` and rejects documents/PDFs. Private content remains access-controlled via `MediaContentService`/attachment ownership checks.
- **Acquisition workflow:** automatic inventory intake on `COMPLETED` was removed. Intake is now explicit and idempotent at `POST /api/v1/admin/selling-requests/{id}/inventory-intake`. Append-only corrections use `POST/GET /api/v1/admin/selling-requests/{id}/corrections`. PDF/XLSX reports use `GET /api/v1/admin/selling-requests/reports/acquisition?format=pdf|xlsx`. Existing online offer/accept flow still exists beside face-to-face price discussion; confirmation remains open.
- **Gateway/config:** operations security permits public homepage/media GETs and shipping webhook token checks; gateway routes added for all new M08 paths.
- Build/tests/migrations/runtime: `NOT VERIFIED`.
