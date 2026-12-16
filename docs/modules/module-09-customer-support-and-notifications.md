# Module 09 - Customer Support & Notifications

**Service:** `services/revocart-support-notification-service` (`revocart-support-notification-service`, port `8089`)
**Database:** `revocart_support_notification`
**Status:** `PARTIALLY IMPLEMENTED` — implemented finalized-model source baseline (uncommitted) reconciled against expanded approved support/notifications scope. Support tickets/in-app notifications exist; email/SMS delivery, templates, delivery logs, retries, escalation, SLA/assignment and support attachments are `PLANNED`. Buyer notification inbox/read-unread exists although approved exclusion states no buyer notification inbox — documented as `OPEN BUSINESS DECISION`.
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Support/Notifications ERD](../architecture/05-service-erds.md#8-m09-supportnotifications--revocart_support_notification) · [Notifications Sequence](../architecture/06-critical-workflow-sequence-diagrams.md#5-in-app-notification-generation-and-planned-email-sms-delivery) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Buyer support tickets and ticket messages; admin ticket queue/detail/status/messages (`IMPLEMENTED`).
- In-app notification records per user (unread count, list, mark read, read all) (`IMPLEMENTED` baseline — **conflict with approved exclusion`, see below).
- Internal notification creation endpoint for other services (orders, operations/acquisition lifecycle, payments) and internal stats for reporting (`IMPLEMENTED` in-app only).
- No seller/partner support portal; only `BUYER` and `ADMIN` roles (`IMPLEMENTED` model).
- **Expanded scope not implemented:** email/SMS (and push) provider integration, notification templates, delivery logs/retries/DLT, escalation rules, admin/operational alerts, support SLA/assignment/queue routing, support attachments, support status-history table (`PLANNED`, OD-03/OD-12).

---

## 2. Implemented APIs

### Buyer support (`ROLE_BUYER`, `/api/v1/support/tickets`; `@PreAuthorize("hasRole('BUYER')")`)
- `GET` — list own tickets (page/status/query)
- `POST` — create ticket (subject, category, description; reference unique)
- `GET /{id}` — own ticket detail with messages (cross-customer denied/not found; internal notes hidden from customer)
- `POST /{id}/messages` — add customer message

### Admin support (`ROLE_ADMIN`, `/api/v1/admin/support/tickets`; `@PreAuthorize("hasRole('ADMIN')")`)
- `GET` list/filter by status/query/pagination
- `GET /{id}` detail
- `PATCH /{id}/status` — update status (`OPEN/IN_PROGRESS/RESOLVED/CLOSED`, `resolved_at` handling)
- `POST /{id}/messages` — customer-visible or internal note (`internal` boolean)

### Notifications (`/api/v1/notifications`, `@PreAuthorize("hasAnyRole('BUYER','ADMIN')")`)
- `GET` — list own notifications (ownership by recipient)
- `GET /unread-count`
- `PATCH /{id}/read` — mark own notification read
- `POST /read-all` — mark all own notifications read
- Cross-user read returns not-found.
- **Conflict (`OPEN BUSINESS DECISION` D-03/OD-03):** approved exclusions state there should be **no buyer notification inbox/read-unread**; current code exposes this entire API and `notifications.is_read`/`read_at` columns. Not changed in this documentation pass.

### Internal (`/internal/v1`, `X-Internal-Token` constant-time)
- `POST /notifications` — create in-app notification for recipient (`CreateNotificationRequest` with user/recipient, type, title, body/message, related entity type/id)
- `GET /support/stats` — support counts for reporting
- `GET /notifications/stats` — notification counts for reporting

**Public webhook matcher:** `/api/v1/webhooks/notifications/**` routed/permitted at gateway/security but **no handler/controller** exists (`CONFIGURED ONLY`); prior audit returned downstream 500 rather than 404. No email/SMS provider webhook integration.

---

## 3. Data & Integration

- V2 `notifications_and_support.sql` owns 3 tables:
  - `notifications`: `user_id`, `type`, `title`, `message`, `related_entity_type`, `related_entity_id`, `is_read`, `created_at`, `read_at`; indexes on user/created and unread. **No delivery channel/status/attempt/error/template columns.**
  - `support_tickets`: unique `ticket_reference`, `user_id`, subject, category, description, `status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')`, created/updated/resolved timestamps. **No assignee/priority/SLA columns.**
  - `support_ticket_messages`: ticket FK, author id/role, message, `internal` boolean, created_at.
  - There is **no `support_ticket_status_history` table**; earlier module text claiming status history was inaccurate. See [ERD](../architecture/05-service-erds.md#8-m09-supportnotifications--revocart_support_notification).
- Called by operations service `NotificationInternalClient` for selling lifecycle/milestone notifications; orders service for order confirmation/cancellation notifications; payment/operations path uses operations call. Notification records are local/in-app only; external email/SMS delivery adapters are not implemented.
- Internal client calls have no Kafka/outbox in this service; Kafka YAML config is `CONFIGURED ONLY` (no producer/consumer). No templates/logs/retry/escalation pipeline.

---

## 4. Security

- Buyer support controller `hasRole('BUYER')` with owner filters; admin support controller `hasRole('ADMIN')` + admin matcher; notifications require `BUYER`/`ADMIN` with recipient ownership checks; internal controller validates token constant-time.
- Gateway applies broad `ADMIN`/`BUYER` group to `/api/v1/support/**` and `/api/v1/notifications/**`; method guards and ownership enforced downstream.
- Fine-grained support permission seeds (`SUPPORT_READ`, `SUPPORT_ESCALATE`) are legacy identity rows and **not enforced** here (`PLANNED`, OD-05).
- Support ticket messages with `internal=true` are filtered from buyer views (service behavior; verify per endpoint if changed).

---

## 5. Limitations / Open Business Decisions

- **OD-03 (`OPEN BUSINESS DECISION`):** buyer notification inbox/read-unread exists despite approved exclusion — remove/deprecate endpoints/columns or approve exception; decide in-app vs email/SMS scope and what customer-facing notification experience should remain.
- **OD-12/OD-13 (`OPEN BUSINESS DECISION`):** production email/SMS/push provider integrations, templates, delivery logs/retries/DLT, escalation rules, admin alerts; webhook paths prior audit 500; tests/CI (historical 3 tests; fresh execution **`NOT VERIFIED`**).
- **OD-13 (`OPEN BUSINESS DECISION`):** support SLA/assignment/queue routing/priority, support attachments, ticket status history model, notification API contract/idempotency.
- **Status:** `PARTIALLY IMPLEMENTED`; in-app notification creation exists but expanded omni-channel requirements are `PLANNED`.
