# Module 09 — Customer Support & Notifications

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 4 — RevoCart Operations  
**Reconciled Proposed Service(s):** #15 Customer Support Service + #16 Notification Service (`revocart-support-notification-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 09 manages customer/partner support operations and platform-wide outbound messaging across two separated sub-domains:
1. **Customer Support Sub-Domain (#15):** Buyer support tickets & partner supply/enquiry disputes, ticket categories/priority/queues, conversation threads & internal agent notes, assignment to support agents, escalation workflows, SLA tracking, resolution/closure, and customer satisfaction (CSAT) feedback.
2. **Notification Sub-Domain (#16):** Email (**Amazon SES**), SMS/OTP (**selected Indian SMS provider**), and website/in-app notification dispatch, versioned notification templates, user channel preferences, delivery attempt tracking, provider response logging, bounded retries, DLQ handling, and event-driven notification orchestration.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream (Events)** | All Business Modules (**M01–M08**) | Domain events (`OrderPlaced`, `PaymentCaptured`, `ShipmentCreated`, `RepairStatusChanged`, `PartnerApproved`, `UserAccountRegistered`, etc.) trigger notifications |
| **Upstream (Sync)** | **M01** Identity & **M08** Workforce | Resolves `SUPPORT_AGENT` availability/queues and user contact channels (or receives safe target references) |
| **Peer (Read)** | **M06** Orders, **M02** Partner, **M08** Repairs | Support UI/agents reference order/repair/partner IDs on tickets (`ticket_context_ref`) |
| **Downstream (Async)** | **M10** Reporting & Analytics | Support SLA metrics, ticket volume, and notification delivery metrics |
| **External** | **Amazon SES**, **Indian SMS Provider** (`OPEN DECISION`), **Amazon S3** | Email dispatch, SMS/OTP dispatch, and ticket attachment storage (private S3) |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **Non-Blocking Notification Rule:** Failure to deliver an email, SMS, or website notification must **never** roll back an already committed order, payment, or inventory mutation.
2. **No Sensitive Data in Payloads:** Notification templates/logs must never store or transmit raw passwords, payment card details, KYC document contents, or Aadhaar/PAN values.
3. **No Repair Job Ownership:** Support owns support tickets and escalations; **M08** owns repair job lifecycle.
4. **Scoped Agent Access:** Support agents only view tickets/conversations permitted by their queue/assignment and least-privilege permissions.

---

## 2. Domain Model & State Transitions

### 2.1 Support Ticket Lifecycle (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> OPEN: Buyer or Partner creates ticket
    OPEN --> ASSIGNED: Queued & assigned to Support Agent
    ASSIGNED --> IN_PROGRESS: Agent investigates / replies
    IN_PROGRESS --> WAITING_ON_CUSTOMER: Agent requests info
    WAITING_ON_CUSTOMER --> IN_PROGRESS: Customer/Partner replies
    IN_PROGRESS --> ESCALATED: Escalated to L2/Supervisor/Operations
    ESCALATED --> IN_PROGRESS: Escalation reviewed
    IN_PROGRESS --> RESOLVED: Resolution provided
    RESOLVED --> CLOSED: Confirmed or auto-closed after grace period
    RESOLVED --> IN_PROGRESS: Customer reopens within window
```

### 2.2 Notification Delivery Lifecycle (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> QUEUED: Triggered by Kafka event or internal request
    QUEUED --> RENDERED: Template + channel preference verified
    QUEUED --> SUPPRESSED: User opted out (non-transactional)
    RENDERED --> SENT: Provider accepted request
    SENT --> DELIVERED: Provider delivery webhook confirmed
    RENDERED --> RETRY_PENDING: Transient provider error
    RETRY_PENDING --> SENT: Retry succeeded
    RETRY_PENDING --> FAILED_PERMANENT: Max retries exceeded -> Alert/DLQ
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

*Sub-domain separation: `support_*` and `notification_*` tables maintain zero cross-sub-domain SQL foreign keys.*

### 3.1 ER Diagram

```mermaid
erDiagram
    support_tickets ||--o{ support_messages : "contains"
    support_tickets ||--o{ support_escalations : "escalates"
    support_tickets ||--o| support_feedback : "rated_by"

    notification_templates ||--o{ notification_deliveries : "renders"

    support_tickets {
        uuid id PK
        varchar ticket_number UK
        varchar requester_type
        uuid requester_user_id
        varchar category
        varchar priority
        varchar status
        uuid assigned_agent_staff_id
        varchar reference_type
        uuid reference_id
        timestamptz sla_due_at
    }
    notification_deliveries {
        uuid id PK
        uuid source_event_id
        uuid recipient_user_id
        varchar channel
        varchar template_code
        varchar status
        varchar provider_message_id
        int retry_count
        timestamptz sent_at
    }
```

### 3.2 Key Tables

| Sub-Domain | Table | Key Columns & Constraints |
|---|---|---|
| **Support** | `support_tickets` | `id UUID PK`, `ticket_number UNIQUE`, `requester_type` (`BUYER`, `PARTNER`), `requester_user_id UUID NOT NULL`, `partner_id UUID NULL`, `category`, `priority`, `queue_name`, `status`, `assigned_agent_staff_id UUID NULL`, `reference_type` (`ORDER`, `REPAIR`, `SUPPLY_SUBMISSION`, `PAYMENT`), `reference_id UUID NULL`, `sla_due_at TIMESTAMPTZ`, `resolved_at`, `closed_at` |
| **Support** | `support_messages` | `id UUID PK`, `ticket_id FK`, `sender_user_id`, `sender_role`, `is_internal_note BOOLEAN`, `body TEXT`, `attachment_s3_keys JSONB`, `created_at` |
| **Support** | `support_escalations` & `support_feedback` | Escalation reason, target team/supervisor, CSAT rating (1–5) & comment. |
| **Notification** | `notification_templates` | `id UUID PK`, `template_code UNIQUE`, `channel` (`EMAIL`, `SMS`, `WEB_INBOX`), `subject_template`, `body_template`, `provider_template_id` (e.g., DLT template ID for Indian SMS), `active BOOLEAN` |
| **Notification** | `notification_preferences` | `id UUID PK`, `user_id UUID`, `channel`, `category` (`TRANSACTIONAL`, `MARKETING`), `enabled BOOLEAN` |
| **Notification** | `notification_deliveries` | `id UUID PK`, `source_event_id UUID`, `recipient_user_id UUID`, `channel`, `template_code`, `status`, `provider_name`, `provider_message_id`, `retry_count`, `last_error_code`, `UNIQUE (source_event_id, channel, template_code)` |
| **Notification** | `web_notifications` | In-app/website notification inbox (`id`, `user_id`, `title`, `message`, `read_at`, `created_at`). |
| **Infra** | `outbox_events` & `processed_events` | Messaging reliability tables. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_customer_support.sql`
- `V2__init_notifications_and_templates.sql`
- `V3__init_outbox_and_processed_events.sql`

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `POST` | `/api/v1/support/tickets` | `BUYER` / `PARTNER` | `Idempotency-Key` | Create support ticket or partner supply dispute. |
| `GET` | `/api/v1/support/tickets` | `BUYER` / `PARTNER` (own) or Staff (`SUPPORT_READ`) | No | List paginated tickets (strictly owner- or queue-scoped). |
| `POST` | `/api/v1/support/tickets/{ticketId}/messages` | Owner / Assigned Staff | `Idempotency-Key` | Post reply (or internal agent note if `isInternalNote=true`, staff-only). |
| `POST` | `/api/v1/internal/support/tickets/{ticketId}/escalate` | Staff (`SUPPORT_ESCALATE`) | No | Escalate ticket to L2/supervisor. |
| `GET` | `/api/v1/notifications/me` | Authenticated | No | Fetch paginated website/in-app notifications. |
| `PATCH` | `/api/v1/notifications/me/{id}/read` | Authenticated (owner) | No | Mark website notification as read. |
| `PUT` | `/api/v1/notifications/me/preferences` | Authenticated | No | Update marketing/non-transactional channel preferences. |
| `POST` | `/api/v1/internal/notifications/dispatch` | Internal (**M01** OTP, urgent sync) | `Idempotency-Key` | Dispatch urgent synchronous notification (e.g., login OTP SMS). |
| `POST` | `/api/v1/webhooks/notifications/ses` | Public (SNS/SES Verified) | Message ID | Process Amazon SES bounce/complaint notifications idempotently. |

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `SupportTicketCreated`, `SupportTicketEscalated`, `SupportTicketResolved` (`revocart.support.ticket.v1`) -> Notification sub-domain, M10 (SLA reporting).
- **Events Consumed:**
  - `UserAccountRegistered`, `PartnerApproved`, `PurchaseOrderCreated`, `OrderPlaced`, `PaymentCaptured`, `RefundCompleted`, `ShipmentCreated`, `DeliveryStatusUpdated`, `RepairBooked`, `RepairStatusChanged` -> Notification sub-domain renders and dispatches configured notifications idempotently (`UNIQUE (source_event_id, channel, template_code)`).

---

## 6. Security, Provider Adapters & Failure Recovery

- **Provider Isolation:** Amazon SES client and Indian SMS provider client sit behind `EmailSenderPort` and `SmsSenderPort`. Credentials stored strictly in AWS Secrets Manager.
- **OTP Confidentiality:** Synchronous OTP requests from M01 must never persist plain OTP digits in `notification_deliveries` logs/metadata.
- **Internal Notes Isolation:** `support_messages` with `is_internal_note = true` must be filtered out of all `BUYER` and `PARTNER` API responses.
- **Duplicate Event Protection:** Replay of Kafka events checks `processed_events` and unique delivery key so customers never receive duplicate SMS/emails on Kafka retry.

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Replaying `OrderPlaced` Kafka event sends exactly one confirmation email/SMS (`UNIQUE (source_event_id, channel, template_code)`).
- Buyer A cannot read Buyer B's tickets or internal agent notes (`403`/`404`).
- SES transient failure triggers bounded retries without affecting Order/Payment state.
- Transactional notifications (OTP, order/payment confirmations) ignore marketing opt-out flags.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Indian SMS Provider & DLT | Select Indian SMS provider (e.g., MSG91, Twilio, Gupshup, Kaleyra) and complete DLT entity/template registration. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Support SLA Matrix | Exact first-response and resolution SLA durations by ticket category and priority. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Ticket Auto-Assignment | Round-robin, skill/queue-based, or manual supervisor triage. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Bundling | Customer Support (#15) and Notification (#16) documented together in M09 with separate tables and idempotent delivery ledger. |
