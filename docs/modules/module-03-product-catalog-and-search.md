# Module 03 - Product Catalog & Search

**Service:** `services/revocart-catalog-search-service` (`revocart-catalog-search-service`, port `8083`)
**Database:** `revocart_catalog_search`
**Status:** `PARTIALLY IMPLEMENTED` — implemented finalized-model source baseline (uncommitted) reconciled against expanded approved catalog/commerce scope. Catalog owns product master data only; stock authority moved to M04 under approved OD-08. Customer wishlist (CAT-07) is implemented at source level (`IMPLEMENTED` source / `NOT VERIFIED` runtime). Dynamic attributes/variants, reviews, recommendations, media library and Elasticsearch-backed search are `PLANNED`; current search is PostgreSQL filtering.
**Verification:** static read-only review 2026-12-15; execution/build/tests **`NOT VERIFIED`** in this pass.

**Related:** [Requirements Traceability](../traceability/REQUIREMENTS_TRACEABILITY.md) · [Catalog ERD](../architecture/05-service-erds.md#2-m03-catalog--revocart_catalog_search) · [Data/Integration Flows](../architecture/07-data-flow-and-external-integrations.md) · [Architecture 03](../architecture/03-data-events-and-distributed-workflows.md)

---

## 1. Responsibilities

- Own master catalog product definitions sold by RevoCart as `NEW` or `REFURBISHED` only. `USED` is not a valid catalog product type (enforced by DB check) — `USED` is an inventory intake condition (`IMPLEMENTED`).
- Public product listing/detail with SQL search/filter (`query`, category, brand, productType, sort, page, size), category and brand facets (`IMPLEMENTED`).
- Admin product creation/update/listing/stats. Catalog no longer stores or adjusts stock; authoritative availability, reservations and adjustments belong to M04 (`IMPLEMENTED` source; OD-08 direction approved, runtime `NOT VERIFIED`).
- Buyer wishlist for active catalog products (CAT-07): list, add and remove saved products for the authenticated buyer (`IMPLEMENTED` source / `NOT VERIFIED` runtime). Wishlist stores only the user and product link; it never copies stock.
- Internal product lookup and stats for inventory, checkout, orders and reporting. The former internal stock-adjustment endpoint was removed (`IMPLEMENTED` source).

**Expanded scope not implemented here:** dynamic product attributes/variants (current schema has only free-text `specs`, brand/category strings), product media library/uploads (only `image_url` text), customer reviews/ratings, rule-based recommendations, CMS/campaigns/homepage (`PLANNED`); Elasticsearch index/projection (`CONFIGURED ONLY` unused client/health; SQL search `IMPLEMENTED`).

---

## 2. Implemented APIs

### Public (`/api/v1`, anonymous GETs permitted at gateway/security)
- `GET /products` — query, category, brand, productType, sort, page, size
- `GET /products/{id}` — active public product detail
- `GET /categories` — category facets with product counts
- `GET /brands` — brand facets with product counts

### Buyer wishlist (`/api/v1/wishlist`, `@PreAuthorize("hasRole('BUYER')")`)
- `GET` — list the authenticated buyer's saved active products with product details and `savedAt`.
- `POST /items` — save an active product (`{ "productId": "..." }`); idempotent for duplicates; inactive products return `409 PRODUCT_UNAVAILABLE`, unknown products `404 PRODUCT_NOT_FOUND`.
- `DELETE /items/{productId}` — remove a saved product; idempotent.

### Admin (`/api/v1/admin/products`, `@PreAuthorize("hasRole('ADMIN')")`)
- `GET` — list all products (including inactive) with filters
- `POST` — create product (`NEW`/`REFURBISHED`; price >= 0)
- `PUT /{id}` — update product master data (stock is not accepted; availability comes from M04)
- `GET /stats` — catalog stats for admin dashboard/reporting

### Internal (`/internal/v1/catalog`, `X-Internal-Token` required constant-time)
- `GET /stats`
- `GET /products/{id}` — internal product view regardless of public status

The former `POST /products/{id}/stock` endpoint and catalog stock field were removed by `V3__remove_catalog_stock_authority.sql`; M04 is the sole stock authority (OD-08).

**Gateway placeholders:** gateway routes `/api/v1/search/**`, `/api/v1/admin/search/**` to catalog service, but no controllers exist (`CONFIGURED ONLY`); prior audit showed downstream 500 instead of 404. Public security matcher also permits `/api/v1/pricing/products/**` (no handler in M05).

---

## 3. Data & Rules

- Table `catalog_products` (`V2__catalog_products.sql`, with `V3__remove_catalog_stock_authority.sql`): `id` UUID PK, `sku` unique, `name`, `brand`, `category`, `description`, `product_type IN ('NEW','REFURBISHED')`, `price NUMERIC(12,2) >= 0`, `currency` default INR, `image_url`, `specs` TEXT, `status IN ('ACTIVE','INACTIVE')`, `featured` boolean, timestamps. Indexes on `(status, product_type)`, `category`, `brand`. `stock_quantity` was dropped in V3.
- Table `wishlist_items` (`V4__wishlist.sql`): `id` UUID PK, `user_id` UUID (logical M01 reference), `product_id` UUID FK to `catalog_products(id) ON DELETE CASCADE`, `created_at`; unique `(user_id, product_id)`; indexes on user/created and product. Availability is not stored here.
- Seed products: 8 rows inserted by V2 (`NEW`/`REFURBISHED` mix) for local/demo catalog coverage. The V2 seed stock quantities were imported into M04 `inventory_stock_items` at `MAIN-WH` by inventory `V3__inventory_authority_and_reservations.sql` with `OPENING_BALANCE` movements.
- Public queries only return active products; admin queries can inspect all statuses.
- Catalog is product master data only. Inventory availability is authoritative in M04 and combines serialized `AVAILABLE` devices with quantity `on_hand - reserved`; checkout validates through M04 and holds a reservation. Catalog stock is never decremented or restored independently (OD-08, approved direction).
- Search currently uses PostgreSQL-backed catalog filtering; Elasticsearch projection/indexing is not implemented. YAML includes Elasticsearch URI config (likely via shared dependency auto-config) and prior audit found `/actuator/health` 503 DOWN because unused Elasticsearch client (`compatible-with=9`) conflicts with local Elasticsearch 8.17; catalog REST/SQL search still worked.

---

## 4. Security

- Public catalog GET matchers permit anonymous access; admin routes require `ROLE_ADMIN` at security matcher and method level (`AdminProductController` `@PreAuthorize("hasRole('ADMIN')")`); internal controller validates `X-Internal-Token` constant-time.
- No fine-grained permission codes applied to catalog admin endpoints (legacy `CATALOG_WRITE`/`CATALOG_PUBLISH` seeds exist in identity V3 but are not enforced here) — expanded permission-group/cross-service enforcement is `PLANNED` (OD-05).

---

## 5. Limitations / Open Business Decisions

- **OD-08 (direction approved; runtime `NOT VERIFIED`):** M04 is the single stock authority and catalog stock was removed. Store-level availability is exposed by M04 with optional `storeId`; catalog/checkout wiring is source-implemented. Remaining pending details are reservation TTL/payment-failure policy, storefront/serviceability routing, low-stock notification channels and transfer approvals (see architecture `01` §7.1).
- **OD-11 (`OPEN BUSINESS DECISION`):** dynamic catalog attributes/variants, media library/CMS, recommendation inputs/admin configuration; reviews placement and rules are `PLANNED`. Wishlist (CAT-07) has a minimal buyer-owned contract implemented at source level.
- **OD-12 (`OPEN BUSINESS DECISION`):** Elasticsearch disposition (currently unused client causes health DOWN per prior audit) vs implementing search index/projection/events; event-driven catalog/stock updates vs synchronous calls.
- **OD-05 (`OPEN BUSINESS DECISION`):** whether catalog admin endpoints enforce permission codes/groups beyond `ADMIN` role.
- **OD-13 (`OPEN BUSINESS DECISION`):** malformed query parameters (e.g. `page=abc`) returned 500 instead of 400 in prior audit (not re-verified); API error contract and testing consistency.
- **Prior audit runtime defect (2026-12-15; `NOT VERIFIED` in this pass):** `/actuator/health` returned 503 DOWN due Elasticsearch health indicator; catalog REST/SQL search still worked. A prior quick-fix proposal to disable ES health indicator is not an implemented source change.

---

## 6. Continuation Implementation — 2026-12-16 (source only, `NOT VERIFIED`)

- `V5__catalog_attributes_variants_media_recommendations.sql` adds `product_attributes`, `product_attribute_values`, `product_variants`, `product_media`, `recommendation_rules`, plus `catalog_products.compare_price` and `model`.
- `CatalogExtService` + `CatalogExtController` add admin attribute definitions and product attributes, variants, product media/primary media, extended PostgreSQL search filters (category, brand, model, product type, price range, discount range, attributes, variant SKU) and sorting, and rule-based homepage/product/cart recommendations with admin rule CRUD/activation.
- Public APIs: `GET/POST /api/v1/search/products`, `/api/v1/products/{id}/variants|media|attributes`, `/api/v1/recommendations/homepage|products/{id}|cart`.
- Store availability, delivery and pickup filters remain `NOT IMPLEMENTED`: M03 stores no stock and no approved cross-service search/serviceability contract exists. M04 remains stock authority.
- Gateway and catalog security matchers updated for recommendation routes and admin attribute/rule routes. Build/migrations/runtime `NOT VERIFIED`.
