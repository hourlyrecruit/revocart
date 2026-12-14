# Module 03 — Product Catalog & Search Discovery

**Document Status:** Planned Specification — Pending Architectural Review & Approval  
**Target Delivery Phase:** Phase 1 (Product Catalog Core) / Phase 2 (Search & Discovery)  
**Reconciled Proposed Service(s):** #3 Product Catalog Service + #17 Search and Discovery Service (`revocart-catalog-search-service` `PROPOSED — REQUIRES APPROVAL`)  
**Implementation Status:** Planned only — no source code, database, or APIs exist yet.

---

## 1. Module Overview, Dependencies & Exclusions

### 1.1 Purpose & Responsibilities

Module 03 owns customer-facing product definitions and product discovery across two logically separated sub-domains:
1. **Product Catalog Sub-Domain (#3):** Categories, brands, models, technical specifications, product descriptions, attributes, customer-facing product type (`NEW` or `REFURBISHED`), product image/media metadata (S3 object keys), content moderation, and publication state.
2. **Search and Discovery Sub-Domain (#17):** Elasticsearch derived product index, searchable attributes, autocomplete/typeahead suggestions, faceted filtering, sorting, search ranking/relevance, and full/incremental reindex workflows.

### 1.2 Upstream & Downstream Dependencies

| Direction | Peer Module / External System | Interaction Purpose |
|---|---|---|
| **Upstream (Events)** | **M04** Inventory & Refurbishment | `QualityCheckPassed` allows `REFURBISHED` product publication; `StockAvailabilityChanged` updates search availability facets |
| **Upstream (Events)** | **M05** Pricing & Promotions | `PriceOrPromotionChanged` updates indexed display price/promo badges in Search |
| **Downstream** | **M05** Cart & Checkout | Queries M03 Catalog synchronously to verify product existence and `PUBLISHED` + `NEW`/`REFURBISHED` sellable eligibility |
| **Downstream** | **M09** Notification & **M10** Analytics | Consume `ProductPublished` events |
| **External** | **Elasticsearch** & **Amazon S3** | Derived search index (ES) and product media storage (S3) |
| **Cache** | **Redis** | Optional read cache for hot catalog categories/product detail pages |

### 1.3 Explicit Exclusions (Boundary Rules)

1. **No `USED` Customer-Facing Products:** `USED` is an intake condition in M04, never a publishable product type here. Only `NEW` and `REFURBISHED` products may be published.
2. **Refurbished Publication Gate:** A `REFURBISHED` catalog item/SKU must not become `PUBLISHED` without required quality approval signals from M04.
3. **No Stock or Reservation Ownership:** M03 does **not** own stock counts, serial numbers, or reservations (owned by M04).
4. **No Authoritative Pricing:** Search index display prices are derived projections from M05; checkout always queries M05 directly.
5. **Search Index Is Derived & Rebuildable:** Elasticsearch must never be the sole source of truth and must never authorize checkout.

---

## 2. Domain Model & State Transitions

### 2.1 Product Publication State Machine (`PROPOSED — REQUIRES APPROVAL`)

```mermaid
stateDiagram-v2
    [*] --> DRAFT: Admin creates catalog product
    DRAFT --> PENDING_MODERATION: Submitted for content review
    PENDING_MODERATION --> APPROVED_UNPUBLISHED: Content approved (awaiting stock/QC)
    PENDING_MODERATION --> DRAFT: Content rejected (edits required)
    APPROVED_UNPUBLISHED --> PUBLISHED: Sellable eligibility met (NEW or QC-passed REFURBISHED)
    PUBLISHED --> ARCHIVED: Discontinued / unpublished
    APPROVED_UNPUBLISHED --> ARCHIVED: Discontinued
```

---

## 3. Database Design & Elasticsearch Index (`PROPOSED — REQUIRES APPROVAL`)

### 3.1 PostgreSQL ER Diagram (Catalog Sub-Domain Only)

*Search & Discovery owns zero authoritative business tables; it maintains derived Elasticsearch indices and optional reindex job tracking.*

```mermaid
erDiagram
    categories ||--o{ categories : "parent"
    categories ||--o{ product_models : "classifies"
    brands ||--o{ product_models : "owns"
    product_models ||--o{ catalog_products : "instantiates"
    catalog_products ||--o{ product_media : "displays"
    catalog_products ||--o{ product_attributes : "specifies"

    catalog_products {
        uuid id PK
        uuid model_id FK
        varchar sku UK
        varchar title
        varchar product_type
        varchar refurbishment_grade
        varchar publication_status
        boolean quality_gate_satisfied
        timestamptz published_at
    }
```

### 3.2 Core Tables & Indices

| Component | Table / Index | Key Fields & Constraints |
|---|---|---|
| **Catalog DB** | `categories` | `id UUID PK`, `parent_id UUID NULL FK`, `name`, `slug UNIQUE`, `active BOOLEAN` |
| **Catalog DB** | `brands` | `id UUID PK`, `name UNIQUE`, `slug UNIQUE`, `logo_s3_key` |
| **Catalog DB** | `product_models` | `id UUID PK`, `category_id UUID FK`, `brand_id UUID FK`, `model_name`, `base_specs JSONB` |
| **Catalog DB** | `catalog_products` | `id UUID PK`, `model_id UUID FK`, `sku VARCHAR(64) UNIQUE NOT NULL`, `title`, `slug UNIQUE`, `product_type VARCHAR(20) CHECK (product_type IN ('NEW', 'REFURBISHED'))`, `refurbishment_grade VARCHAR(32) NULL`, `publication_status VARCHAR(32) NOT NULL`, `quality_gate_satisfied BOOLEAN NOT NULL DEFAULT FALSE`, `description TEXT`, `created_at`, `updated_at` |
| **Catalog DB** | `product_media` | `id UUID PK`, `product_id UUID FK`, `s3_key`, `media_type`, `sort_order INT`, `is_primary BOOLEAN` |
| **Catalog DB** | `product_attributes` | `id UUID PK`, `product_id UUID FK`, `attr_key`, `attr_value`, `filterable BOOLEAN` |
| **Search DB** | `search_reindex_jobs` | `id UUID PK`, `job_type`, `status`, `processed_count`, `started_at`, `completed_at` |
| **Search ES** | `revocart_products_v1` (Alias) | Indexed fields: `productId`, `sku`, `title` (autocomplete + full-text), `brand`, `categoryPath`, `productType` (`NEW`/`REFURBISHED`), `grade`, `attributes`, `inStock` (derived from M04), `displayPrice` (derived from M05), `popularityScore` |

### 3.3 Flyway Migration Plan (`PROPOSED — REQUIRES APPROVAL`)

- `V1__init_catalog_tables.sql` — Categories, brands, models, catalog products (with `CHECK (product_type IN ('NEW', 'REFURBISHED'))`), media, attributes.
- `V2__init_search_jobs_and_outbox.sql` — `search_reindex_jobs`, `outbox_events`, `processed_events`.

---

## 4. REST API Contract & DTOs (`PROPOSED — REQUIRES APPROVAL`)

### 4.1 Endpoints

| Method | Path | Role / Permission | Idempotency | Description |
|---|---|---|---|---|
| `GET` | `/api/v1/categories` | Public | No | List active category tree. |
| `GET` | `/api/v1/brands` | Public | No | List active brands. |
| `GET` | `/api/v1/products/{productId}` | Public (`PUBLISHED` only; Admins see all) | No | Fetch full product specs and media URLs. |
| `POST` | `/api/v1/admin/products` | `ADMIN` (`CATALOG_WRITE`) | `Idempotency-Key` | Create draft `NEW` or `REFURBISHED` product. |
| `PATCH` | `/api/v1/admin/products/{productId}/publish` | `ADMIN` (`CATALOG_PUBLISH`) | No | Publish product (blocks `REFURBISHED` if `quality_gate_satisfied == false`). |
| `POST` | `/api/v1/admin/products/{productId}/media/upload-url` | `ADMIN` (`CATALOG_WRITE`) | No | Generate pre-signed S3 upload URL after validating MIME/size limits. |
| `GET` | `/api/v1/search/products` | Public | No | Faceted search (`q`, `category`, `brand`, `productType`, `inStock`, `minPrice`, `maxPrice`, `sort`, `page`, `size`). |
| `GET` | `/api/v1/search/autocomplete` | Public | No | Fast prefix/fuzzy title & brand suggestions. |
| `POST` | `/api/v1/admin/search/reindex` | `ADMIN` (`SEARCH_ADMIN`) | `Idempotency-Key` | Trigger asynchronous zero-downtime Elasticsearch alias reindex (`202 Accepted`). |

### 4.2 Key DTOs (`PROPOSED — REQUIRES APPROVAL`)

**`ProductDetailResponse`:**
```json
{
  "productId": "0193f1b5-...",
  "sku": "IPH14-128-REF-A",
  "title": "Apple iPhone 14 128GB Midnight - Refurbished Grade A",
  "productType": "REFURBISHED",
  "refurbishmentGrade": "GRADE_A",
  "publicationStatus": "PUBLISHED",
  "brand": { "id": "...", "name": "Apple" },
  "category": { "id": "...", "name": "Smartphones" },
  "attributes": { "storage": "128GB", "color": "Midnight", "warrantyMonths": "6" },
  "media": [{ "url": "https://cdn-or-signed...", "isPrimary": true }]
}
```

---

## 5. Events Produced, Consumed & Cross-Module Integration

- **Events Produced:**
  - `ProductPublished` / `ProductUpdated` / `ProductUnpublished` (`revocart.catalog.product.v1`) -> Search sub-domain (updates ES index), M05, M09, M10.
- **Events Consumed:**
  - `QualityCheckPassed` (from M04) -> Marks `quality_gate_satisfied = true` for `REFURBISHED` SKU/product eligibility.
  - `InventoryReceived` / `StockAvailabilityChanged` (from M04) -> Search sub-domain updates `inStock` boolean/count bucket in Elasticsearch.
  - `PriceOrPromotionChanged` (from M05) -> Search sub-domain updates derived `displayPrice` / `discountBadge` in Elasticsearch.

---

## 6. Caching, Storage, Search & Failure Recovery

- **Elasticsearch Zero-Downtime Reindex:** Use index aliases (`revocart_products_v1` pointing to `revocart_products_v1_<timestamp>`). Full reindex reads Catalog DB + M04 availability + M05 prices via controlled batch APIs and swaps the alias atomically.
- **Redis Caching:** Cache category tree and `PUBLISHED` product detail DTOs with short TTLs (`PROPOSED — REQUIRES APPROVAL`: e.g., 5–15 min) and evict on `ProductUpdated`/`ProductUnpublished`.
- **Fallback Behavior:** If Elasticsearch is degraded, `/api/v1/search/products` may either return `503` or fall back to degraded PostgreSQL category listing (`OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE`).

---

## 7. Test Plan & Open Decisions

### 7.1 Test Plan

- Reject creating/publishing product with `productType = USED` (`400 Bad Request`).
- Block publishing `REFURBISHED` product when `quality_gate_satisfied == false` (`409` or `422`).
- Verify `ProductPublished` triggers ES index upsert and appears in `/api/v1/search/products`.
- Verify duplicate Kafka events (`StockAvailabilityChanged`) remain idempotent.

### 7.2 Open Decisions & Proposed Approvals

| Type | Item | Details |
|---|---|---|
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Elasticsearch Adoption Timing | Whether Search uses PostgreSQL full-text in Phase 1 and adopts Elasticsearch in Phase 2, or Elasticsearch from Phase 1. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Refurbished SKU Granularity | Whether `REFURBISHED` catalog items are grouped by model + grade (e.g., Grade A/B) or per unique device unit. |
| `OPEN DECISION — NOT SPECIFIED IN ARCHITECTURE` | Media Delivery | Public CDN (CloudFront) over S3 for public catalog product images vs. signed URLs. |
| `PROPOSED — REQUIRES APPROVAL` | Sub-Domain Bundling | Product Catalog (#3) and Search (#17) documented together in M03; Search remains a strictly derived ES consumer. |
