# Module 08 — Repair, Store & Workforce Operations

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 4 — RevoCart Operations  
**Reconciled Proposed Service(s):** #12 Repair and Service Management Service + #13 Store and Location Service + #14 Workforce Management Service (`revocart-operations-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 08 manages RevoCart's physical stores, internal workforce, and customer device repair operations across three strictly bounded sub-domains:
1. **Repair and Service Management Sub-Domain (#12):** Repair bookings & issue intake, device intake condition, diagnosis & itemized estimate workflow, customer estimate approval/rejection, technician assignment reference, repair job status & work history, parts usage references, quality check verification, and repair closure.
2. **Store and Location Sub-Domain (#13):** RevoCart store/service-center profiles, physical addresses, coordinates (via Google Maps Platform), contact details, operating hours, supported services, service-area coverage, and store discovery APIs.
3. **Workforce Management Sub-Domain (#14):** RevoCart internal staff profiles (`TECHNICIAN`, `SUPPORT_AGENT`, `STORE_OPERATOR`, `WAREHOUSE_STAFF`, `QUALITY_STAFF`), departments, active/engagement status, assigned store/service area, supervisor hierarchy, technician skills/certifications, shifts/schedules/availability, work allocation, and workforce operational metrics.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream** | **M01** Identity & Access | `userId` linkage for internal staff identities and `BUYER` repair bookings |
| **Peer** | **M04** Inventory | Store `locationId` references for inventory locations; optional spare-parts stock reservation |
| **Peer** | **M07** Payment | Optional online payment collection for approved repair estimates |
| **Peer** | **M06** Fulfillment | Optional courier pickup/return delivery for mail-in repairs (`OPEN DECISION`) |
| **Downstream (Async)** | **M09** Support & Notification | Repair booking/estimate/completion alerts; support escalation linkage |
| **Downstream (Async)** | **M10** Reporting & Analytics | Repair turnaround, technician utilization, and store SLA reporting |
| **External** | **Google Maps Platform** (`PROPOSED`) & **Amazon S3** | Store geocoding/service-area discovery (Maps) and intake/repair evidence photos (S3) |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **Workforce ≠ Partners or Public Roles:** RevoCart workforce members are internal employees/contractors, **not** `PARTNER` accounts and **not** extra public application roles.
2. **No Credential Storage:** **M01 Identity** owns passwords, tokens, and authorization enforcement; M08 Workforce owns staff profiles, skills, schedules, and operational assignments.
3. **No Stock Quantity Ownership:** **M04 Inventory** owns sellable/spare-parts stock by `locationId`; M08 Store owns store master data only.
4. **No Support Ticket Ownership:** **M09 Customer Support** owns support tickets and escalations, not repair job records.

---

## 2. Domain Model & State Transitions

### 2.1 Repair Job State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> BOOKED: Buyer books repair slot/location
    BOOKED --> INTAKE_RECEIVED: Staff records physical device intake
    INTAKE_RECEIVED --> DIAGNOSIS_IN_PROGRESS: Technician assigned
    DIAGNOSIS_IN_PROGRESS --> ESTIMATE_PENDING_APPROVAL: Technician submits estimate
    ESTIMATE_PENDING_APPROVAL --> IN_REPAIR: Buyer approves estimate
    ESTIMATE_PENDING_APPROVAL --> RETURN_WITHOUT_REPAIR: Buyer rejects estimate
    IN_REPAIR --> QUALITY_CHECK_PENDING: Technician completes work
    QUALITY_CHECK_PENDING --> READY_FOR_DELIVERY: Quality staff verifies repair
    QUALITY_CHECK_PENDING --> IN_REPAIR: Failed QC (rework)
    READY_FOR_DELIVERY --> COMPLETED: Payment settled & device handed over
    RETURN_WITHOUT_REPAIR --> COMPLETED: Device returned to buyer
    BOOKED --> CANCELLED: Cancelled before intake
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

*Sub-domain separation: `repair_*`, `store_*`, and `workforce_*` tables maintain zero cross-sub-domain SQL foreign keys.*

### 3.1 ER Diagram

```mermaid
erDiagram
    stores ||--o{ store_operating_hours : "opens"
    stores ||--o{ store_services : "offers"

    workforce_staff ||--o{ workforce_skills : "holds"
    workforce_staff ||--o{ workforce_schedules : "works"
    workforce_staff ||--o{ workforce_assignments : "assigned"

    repair_jobs ||--o{ repair_estimates : "quotes"
    repair_jobs ||--o{ repair_work_logs : "logs"
    repair_jobs ||--o{ repair_parts_used : "consumes"

    stores {
        uuid id PK
        varchar store_code UK
        varchar name
        numeric latitude
        numeric longitude
        varchar service_radius_km
        boolean active
    }
    workforce_staff {
        uuid id PK
        uuid user_id UK
        varchar employee_code UK
        varchar department
        varchar job_function
        uuid primary_store_id
        uuid supervisor_staff_id
        varchar employment_status
    }
    repair_jobs {
        uuid id PK
        varchar repair_number UK
        uuid buyer_id
        uuid store_id
        uuid assigned_technician_staff_id
        varchar device_brand_model
        varchar serial_or_imei
        varchar repair_status
        boolean quality_verified
    }
```

### 3.2 Key Tables

| Sub-Domain | Table | Key Columns & Constraints |
|---|---|---|
| **Store** | `stores`, `store_operating_hours`, `store_services`, `store_service_areas` | `id UUID PK`, `store_code UNIQUE`, `name`, `address_json JSONB`, `latitude`, `longitude`, `service_radius_km`, `capabilities` (`REPAIR_DROPOFF`, `WAREHOUSE`, `PICKUP`), `active BOOLEAN`. |
| **Workforce** | `workforce_staff` | `id UUID PK`, `user_id UUID UNIQUE NOT NULL` (links M01), `employee_code UNIQUE`, `department`, `job_function` (`TECHNICIAN`, `SUPPORT_AGENT`, `STORE_OPERATOR`, `WAREHOUSE_STAFF`, `QUALITY_STAFF`), `primary_store_id UUID`, `supervisor_staff_id UUID NULL`, `employment_status` (`ACTIVE`, `ON_LEAVE`, `OFFBOARDED`) |
| **Workforce** | `workforce_skills`, `workforce_schedules`, `workforce_assignments` | Technician device/brand certifications, shift slots, active assignment links (`assignment_type`, `target_id`, `status`). |
| **Repair** | `repair_jobs` | `id UUID PK`, `repair_number UNIQUE`, `buyer_id UUID NOT NULL`, `store_id UUID NOT NULL`, `assigned_technician_staff_id UUID NULL`, `device_category`, `device_brand_model`, `serial_or_imei`, `issue_description`, `intake_condition_s3_keys JSONB`, `repair_status`, `quality_verified BOOLEAN`, `version BIGINT` |
| **Repair** | `repair_estimates` | `id UUID PK`, `repair_job_id FK`, `estimate_version`, `line_items JSONB`, `total_amount`, `currency`, `customer_decision` (`PENDING`, `APPROVED`, `REJECTED`), `decided_at` |
| **Repair** | `repair_work_logs`, `repair_parts_used`, `repair_quality_checks` | Diagnostic notes, technician work logs, parts references, quality sign-off (`quality_staff_id`, `passed`, `notes`). |
| **Infra** | `outbox_events` & `processed_events` | Transactional Outbox and Kafka deduplication. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_stores_and_locations.sql`
- `V2__init_workforce_management.sql`
- `V3__init_repair_jobs_and_estimates.sql`
- `V4__init_outbox_and_processed_events.sql`

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `GET` | `/api/v1/stores` | Public | No | Discover RevoCart stores by city/coordinates/service type. |
| `POST` | `/api/v1/admin/stores` | `ADMIN` (`STORE_MANAGE`) | `Idempotency-Key` | Create/update RevoCart store profile & geocode via Google Maps adapter. |
| `POST` | `/api/v1/admin/workforce/staff` | `ADMIN` (`WORKFORCE_MANAGE`) | `Idempotency-Key` | Create staff profile linked to M01 `userId`, job function, skills, and store. |
| `PUT` | `/api/v1/admin/workforce/staff/{staffId}/schedule` | `ADMIN` / Supervisor (`WORKFORCE_SCHEDULE`) | No | Update shifts/availability. |
| `POST` | `/api/v1/repairs` | `BUYER` | `Idempotency-Key` | Book device repair at a store/service slot. |
| `GET` | `/api/v1/repairs/{repairId}` | `BUYER` (owner) / Assigned Staff | No | View repair status, intake details, and itemized estimate. |
| `POST` | `/api/v1/internal/repairs/{repairId}/assign-technician` | Supervisor (`REPAIR_ASSIGN`) | No | Assign eligible technician (verifies active status, skill, and shift availability). |
| `POST` | `/api/v1/internal/repairs/{repairId}/estimates` | Technician (`REPAIR_DIAGNOSE`) | `Idempotency-Key` | Submit diagnosis & cost estimate for buyer approval. |
| `POST` | `/api/v1/repairs/{repairId}/estimate/decision` | `BUYER` (owner) | `Idempotency-Key` | Approve or reject repair estimate (`APPROVED` / `REJECTED`). |
| `POST` | `/api/v1/internal/repairs/{repairId}/quality-check` | Quality Staff (`REPAIR_QC`) | No | Verify repair completion before customer handover. |

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `RepairBooked`, `RepairEstimateSubmitted`, `RepairStatusChanged` (`revocart.repair.lifecycle.v1`) -> M09 (Customer SMS/email/web updates), M10.
  - `TechnicianAssigned` (`revocart.workforce.assignment.v1`) -> Repair sub-domain, M09 (Notify technician/customer).
  - `StaffOffboarded` (`revocart.workforce.staff.v1` `PROPOSED`) -> M01 (Revoke staff permissions).
- **Events Consumed:**
  - `UserAccountStatusChanged` (from M01) -> Blocks work assignment if staff identity is suspended/deactivated.

---

## 6. Security, External Integrations & Recovery

- **Google Maps Adapter:** Behind `StoreGeocodingPort`; bounded timeouts; store coordinates cached in PostgreSQL (`stores.latitude/longitude`) so store discovery does not depend on live Maps API calls per read.
- **Least-Privilege Staff Access:** Technicians can only submit diagnosis/work logs on `repair_jobs` where `assigned_technician_staff_id == caller.staffId` (or supervisor override permission). Quality sign-off requires `QUALITY_STAFF` permission distinct from the performing technician (`OPEN DECISION` segregation of duties).
- **Retention:** Repair history retained per approved retention policy (`OPEN DECISION`).

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Buyer cannot approve/reject another buyer's repair estimate (`403 Forbidden`).
- Technician cannot move repair to `IN_REPAIR` while `customer_decision != APPROVED`.
- Assigning an `OFFBOARDED` or suspended staff member fails validation (`400` / `409`).
- Store discovery filters accurately by active store capabilities and coordinates.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Repair Booking Logistics | Whether repairs support doorstep courier pickup/drop via M06 Fulfillment in addition to walk-in store drop-off. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Diagnostic Fee & Rejection | Whether rejecting an estimate incurs a diagnostic fee before device return. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Repair Warranty & Retention | Post-repair warranty coverage duration and repair history retention period. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Segregation of Duties | Whether the technician performing a repair may sign off QC or a separate `QUALITY_STAFF` member is mandatory. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Bundling | Repair (#12), Store (#13), and Workforce (#14) bundled in M08 with isolated sub-domain tables. |
