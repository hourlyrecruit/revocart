# Module 02 — Partner & Procurement Management

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 1 (Partner Onboarding & KYC) / Phase 2 (Procurement & Receiving)  
**Reconciled Proposed Service(s):** #2 Partner Management Service + #4 Procurement Service (`revocart-partner-procurement-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 02 manages RevoCart's B2B supplier side across two tightly coupled, internally isolated sub-domains:
1. **Partner Management Sub-Domain (#2):** Partner application & onboarding, business profile, KYC verification workflow state (with authorized Indian KYC provider), partner approval/rejection/suspension, supply agreements/terms, partner supply submissions (`NEW`, `USED` intake, or `REFURBISHED`), and partner-facing supply status/audit history.
2. **Procurement Sub-Domain (#4):** RevoCart procurement requests, partner quotations & commercial review, Purchase Orders (POs), receiving instructions, goods-receipt coordination, discrepancy handling, and partner payable/settlement reference generation.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream** | **M01** Identity & Access | `userId` ownership for `PARTNER` accounts and `ADMIN` reviewers |
| **Upstream** | **M03** Product Catalog | References existing catalog product/model IDs when submitting/procuring known SKUs |
| **Downstream** | **M04** Inventory & Refurbishment | Notifies accepted supply / goods receipt so M04 creates physical stock or `USED` refurbishment intake |
| **Downstream** | **M07** Payment | Consumes payable/settlement references for partner payout execution |
| **Downstream** | **M09** Notification & Support | Partner status emails/SMS; partner supply dispute tickets |
| **External** | Authorized Indian KYC Provider (`OPEN DECISION`) | Business/identity KYC verification |
| **External** | Amazon S3 (Private Bucket) | Partner KYC documents, signed agreements, invoices/challans |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **No Direct Buyer Sales:** Partners never transact directly with buyers, own buyer orders, or set buyer-facing retail prices.
2. **No Automatic Catalog Publication:** Partner supply submissions do **not** automatically create sellable items in M03 Product Catalog.
3. **No Stock Balance Ownership:** Procurement records commercial acquisition and receiving intent; **M04 Inventory** is the authoritative owner of physical stock quantities, serials, and reservations.
4. **No Payment Execution:** Procurement records payable/cost references; **M07 Payment** executes partner payouts.

---

## 2. Domain Model & State Transitions

### 2.1 Partner Onboarding & KYC State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> APPLIED: Partner submits profile
    APPLIED --> KYC_PENDING: Consent captured & KYC initiated
    KYC_PENDING --> UNDER_REVIEW: Provider verification received
    KYC_PENDING --> KYC_FAILED: Provider verification failed
    KYC_FAILED --> KYC_PENDING: Partner resubmits KYC
    UNDER_REVIEW --> APPROVED: Admin approves + agreement signed
    UNDER_REVIEW --> REJECTED: Admin rejects
    APPROVED --> SUSPENDED: Policy/quality breach or admin action
    SUSPENDED --> APPROVED: Admin reinstates
```

### 2.2 Supply Submission & Procurement PO Lifecycle (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED: Partner submits supply offer
    SUBMITTED --> COMMERCIAL_REVIEW: Procurement reviews terms/pricing
    COMMERCIAL_REVIEW --> ACCEPTED: Supply accepted -> PO generated
    COMMERCIAL_REVIEW --> REJECTED: Offer declined
    ACCEPTED --> DISPATCHED: Partner ships/delivers lot
    DISPATCHED --> RECEIVING_IN_PROGRESS: Warehouse receives lot
    RECEIVING_IN_PROGRESS --> RECEIVED_COMPLETE: Quantities & docs matched
    RECEIVING_IN_PROGRESS --> DISCREPANCY_OPEN: Shortage/damage/mismatch
    DISCREPANCY_OPEN --> RECEIVED_COMPLETE: Discrepancy resolved
```

---

## 3. Database Design & Flyway Plan (`PROPOSED — REQUIRES APPROVAL`)

**Schema Segregation Rule:** Keep `partner_*` tables and `procurement_*` tables strictly separated with **no SQL foreign keys** between the two sub-domains (referencing `partner_id` / `submission_id` as scalar UUIDs) to preserve future split capability into Services #2 and #4.

### 3.1 ER Diagram

```mermaid
erDiagram
    partner_profiles ||--o{ partner_kyc_records : "has"
    partner_profiles ||--o{ partner_agreements : "signs"
    partner_profiles ||--o{ partner_supply_submissions : "submits"
    partner_supply_submissions ||--o{ partner_supply_items : "contains"

    procurement_requests ||--o{ partner_quotations : "receives"
    procurement_purchase_orders ||--o{ procurement_po_items : "has"
    procurement_purchase_orders ||--o{ goods_receipts : "recorded_against"

    partner_profiles {
        uuid id PK
        uuid owner_user_id
        varchar business_name
        varchar partner_status
        varchar kyc_status
        timestamptz created_at
    }
    partner_kyc_records {
        uuid id PK
        uuid partner_id FK
        varchar provider_ref_id
        varchar verification_status
        boolean consent_captured
        varchar s3_doc_key
        timestamptz verified_at
    }
    procurement_purchase_orders {
        uuid id PK
        varchar po_number UK
        uuid partner_id
        uuid submission_id
        uuid target_store_or_warehouse_id
        varchar status
        numeric total_supply_cost
        varchar currency
        timestamptz created_at
    }
```

### 3.2 Key Tables

| Sub-Domain | Table | Key Columns & Constraints |
|---|---|---|
| **Partner** | `partner_profiles` | `id UUID PK`, `owner_user_id UUID NOT NULL`, `business_name`, `business_type`, `gstin_ref` (masked/encrypted `OPEN DECISION`), `partner_status`, `kyc_status`, `created_at`, `updated_at` |
| **Partner** | `partner_kyc_records` | `id UUID PK`, `partner_id UUID FK`, `provider_name`, `provider_tx_ref UNIQUE`, `verification_status`, `consent_captured BOOLEAN NOT NULL`, `consent_timestamp`, `s3_doc_key` (private bucket), `reviewed_by_admin_id UUID`, `audit_notes` |
| **Partner** | `partner_agreements` | `id UUID PK`, `partner_id UUID FK`, `agreement_version`, `s3_agreement_key`, `accepted_at`, `effective_from`, `effective_to` |
| **Partner** | `partner_supply_submissions` & `partner_supply_items` | `id UUID PK`, `partner_id UUID FK`, `supply_condition` (`NEW`, `USED`, `REFURBISHED`), `status`, `notes`; items hold `catalog_product_id UUID NULL`, `brand`, `model`, `quantity`, `proposed_unit_cost` |
| **Procurement** | `procurement_requests` & `partner_quotations` | RevoCart-initiated RFQs and partner quote responses with commercial review status. |
| **Procurement** | `procurement_purchase_orders` & `procurement_po_items` | `id UUID PK`, `po_number UNIQUE`, `partner_id UUID`, `submission_id UUID NULL`, `target_location_id UUID`, `status`, `total_supply_cost NUMERIC(14,2)`, `currency`, `settlement_ref` |
| **Procurement** | `goods_receipts` & `goods_receipt_discrepancies` | `id UUID PK`, `po_id UUID FK`, `received_by_staff_id UUID`, `received_qty`, `damaged_qty`, `discrepancy_status`, `resolution_notes` |
| **Shared Infra** | `outbox_events` & `processed_events` | Transactional Outbox and idempotent Kafka consumer deduplication. |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_partner_schema.sql` — Partner profiles, KYC records, agreements, supply submissions, audit history.
- `V2__init_procurement_schema.sql` — Procurement requests, quotations, POs, goods receipts, discrepancies.
- `V3__init_outbox_and_processed_events.sql` — Messaging reliability tables.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `POST` | `/api/v1/partners/applications` | `BUYER` or `PARTNER` (authenticated) | `Idempotency-Key` | Apply to become a RevoCart partner. |
| `POST` | `/api/v1/partners/{partnerId}/kyc` | `PARTNER` (owner) | `Idempotency-Key` | Submit KYC consent & initiate verification / upload doc via pre-signed S3 URL. |
| `GET` | `/api/v1/partners/me` | `PARTNER` | No | Fetch own partner profile, KYC state, and agreements. |
| `POST` | `/api/v1/admin/partners/{partnerId}/decision` | `ADMIN` (`PARTNER_APPROVE`) | No | Approve, reject, or suspend partner with mandatory audit reason. |
| `POST` | `/api/v1/partners/me/supply-submissions` | `PARTNER` (must be `APPROVED`) | `Idempotency-Key` | Submit inventory lot (`NEW`, `USED`, or `REFURBISHED` source). |
| `GET` | `/api/v1/partners/me/purchase-orders` | `PARTNER` (owner-scoped) | No | Paginated list of partner's POs and receiving status. |
| `POST` | `/api/v1/admin/procurement/purchase-orders` | `ADMIN` (`PROCUREMENT_CREATE`) | `Idempotency-Key` | Accept supply submission / create PO. |
| `POST` | `/api/v1/internal/procurement/purchase-orders/{poId}/goods-receipt` | Staff (`WAREHOUSE_RECEIVE`) | `Idempotency-Key` | Record physical receipt & discrepancies at warehouse/store. |

### 4.2 Key DTOs (`PROPOSED — REQUIRES APPROVAL`)

**`SupplySubmissionRequest`:**
```json
{
  "supplyCondition": "USED",
  "notes": "Bulk corporate trade-in smartphones, Grade B/C intake",
  "items": [
    {
      "catalogModelRef": "Apple iPhone 14 128GB",
      "quantity": 25,
      "proposedUnitCost": 28500.00,
      "currency": "INR"
    }
  ]
}
```
*Rule:* `supplyCondition` `USED` is valid for partner supply submission and routes to M04 Refurbishment & Quality upon receipt—never directly to sellable retail stock.

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `PartnerApproved` / `PartnerSuspended` (`revocart.partner.status.v1`) -> M09 (Notify partner), M10 (Analytics).
  - `SupplySubmissionAccepted` (`revocart.partner.supply-accepted.v1`) -> M09, M10.
  - `PurchaseOrderCreated` (`revocart.procurement.po.v1`) -> M09 (Notify partner), M10.
  - `GoodsReceived` (`revocart.procurement.po.v1`) -> **M04 Inventory & Refurbishment** (triggers stock receipt for `NEW`/`REFURBISHED` after checks, or device intake workflow for `USED`), M10.
- **Events Consumed:**
  - `UserAccountStatusChanged` (from M01) -> Suspend partner operations if owner account suspended/deactivated.
  - `PartnerPayoutRecorded` (from M07) -> Update settlement status reference on PO/payable record.

---

## 6. Security, External Integrations & Recovery

- **KYC Privacy:** Raw KYC documents live strictly in private S3 buckets with short-lived pre-signed access restricted to authorized `ADMIN` (`KYC_REVIEW`) personnel; every access is logged in an immutable audit table. Never return S3 keys or raw ID numbers in public DTOs or Kafka events.
- **KYC Provider Adapter:** Webhook/polling reconciliation handles asynchronous KYC verification delays.
- **Partner Isolation:** `PARTNER` endpoints strictly filter by `partnerId` resolved from the authenticated user; unapproved or suspended partners receive `403 Forbidden` on supply submission endpoints.

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Only `APPROVED` partners can submit supply offers (`SUSPENDED` / `KYC_PENDING` rejected with `403`).
- `PARTNER` A cannot view `PARTNER` B's POs or KYC records (`403`/`404`).
- `GoodsReceived` emits outbox event atomically with PO receipt status update.
- Discrepancy workflow blocks full settlement reference until discrepancy is resolved.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Indian KYC Provider & Required Docs | Select provider and exact KYC checks (GSTIN, PAN, Aadhaar/eKYC, bank penny-drop, company incorporation). |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Partner Settlement Terms | Payment terms (Net-15/Net-30, post-QC vs. post-receipt, discrepancy holdback rules). |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Data Retention | Retention period for rejected KYC applications and signed partner agreements. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Packaging | Partner (#2) and Procurement (#4) bundled in M02 with separated `partner_*` / `procurement_*` tables. |
