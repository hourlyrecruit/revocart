package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.dto.request.AttributeRequest;
import com.revocart.catalogsearch.dto.request.ProductMediaRequest;
import com.revocart.catalogsearch.dto.request.RecommendationRuleRequest;
import com.revocart.catalogsearch.dto.request.SearchRequest;
import com.revocart.catalogsearch.dto.request.VariantRequest;
import com.revocart.catalogsearch.dto.response.AttributeResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.dto.response.RecommendationRuleResponse;
import com.revocart.catalogsearch.dto.response.SearchProductResponse;
import com.revocart.catalogsearch.dto.response.VariantResponse;
import com.revocart.catalogsearch.exception.ApiException;
import com.revocart.catalogsearch.mapper.CatalogExtMapper;
import com.revocart.catalogsearch.mapper.CatalogMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
public class CatalogExtRepository {

    private static final Set<String> RULE_TYPES = Set.of("FEATURED_FIRST", "SAME_CATEGORY", "SAME_BRAND",
            "PRICE_NEAR", "CART_COMPLEMENTARY");
    private static final Set<String> DATA_TYPES = Set.of("TEXT", "NUMBER", "BOOLEAN");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public CatalogExtRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    // Attributes

    public AttributeResponse createAttribute(AttributeRequest request) {
        if (request == null || blank(request.name()) || blank(request.slug())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Attribute name and slug are required.");
        }
        String dataType = request.dataType() == null ? "TEXT" : request.dataType().trim().toUpperCase(Locale.ROOT);
        if (!DATA_TYPES.contains(dataType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATA_TYPE", "Data type must be TEXT, NUMBER or BOOLEAN.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO product_attributes (id, name, slug, data_type, unit, filterable, display_order, active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, NOW())
                """, id, request.name().trim(), request.slug().trim().toLowerCase(Locale.ROOT), dataType,
                blankToNull(request.unit()), request.filterable() == null || request.filterable(),
                request.displayOrder() == null ? 0 : request.displayOrder());
        return getAttribute(id);
    }

    public List<AttributeResponse> listAttributes() {
        return jdbc.query("SELECT * FROM product_attributes ORDER BY display_order, name",
                (rs, n) -> CatalogExtMapper.mapAttribute(rs));
    }

    public AttributeResponse getAttribute(UUID id) {
        List<AttributeResponse> rows = jdbc.query("SELECT * FROM product_attributes WHERE id = ?",
                (rs, n) -> CatalogExtMapper.mapAttribute(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ATTRIBUTE_NOT_FOUND", "Attribute was not found.");
        }
        return rows.get(0);
    }

    public void setProductAttributeValues(UUID productId, Map<String, Object> values) {
        ensureProduct(productId);
        if (values == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Attribute values are required.");
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            List<AttributeResponse> attrs = jdbc.query("""
                    SELECT * FROM product_attributes WHERE UPPER(slug) = UPPER(?) OR UPPER(name) = UPPER(?)
                    """, (rs, n) -> CatalogExtMapper.mapAttribute(rs), entry.getKey().trim(), entry.getKey().trim());
            if (attrs.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ATTRIBUTE_NOT_FOUND",
                        "Unknown attribute: " + entry.getKey());
            }
            AttributeResponse attr = attrs.get(0);
            if (!attr.active()) {
                throw new ApiException(HttpStatus.CONFLICT, "ATTRIBUTE_INACTIVE", "Attribute is inactive: " + attr.name());
            }
            String text = entry.getValue() == null ? null : String.valueOf(entry.getValue());
            BigDecimal number = null;
            if (entry.getValue() != null && !"TEXT".equals(attr.dataType())) {
                try {
                    number = new BigDecimal(String.valueOf(entry.getValue()).trim());
                } catch (RuntimeException ex) {
                    if ("NUMBER".equals(attr.dataType())) {
                        throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ATTRIBUTE_VALUE",
                                "Attribute '" + attr.name() + "' expects a numeric value.");
                    }
                    number = null;
                }
            }
            jdbc.update("DELETE FROM product_attribute_values WHERE product_id = ? AND variant_id IS NULL AND attribute_id = ?",
                    productId, attr.id());
            jdbc.update("""
                    INSERT INTO product_attribute_values (id, product_id, variant_id, attribute_id, value_text, value_number, created_at)
                    VALUES (?, ?, NULL, ?, ?, ?, NOW())
                    """, UUID.randomUUID(), productId, attr.id(), text, number);
        }
    }

    public Map<String, Object> getProductAttributeValues(UUID productId) {
        ensureProduct(productId);
        Map<String, Object> values = new LinkedHashMap<>();
        jdbc.query("""
                SELECT a.slug, v.value_text, v.value_number FROM product_attribute_values v
                JOIN product_attributes a ON a.id = v.attribute_id
                WHERE v.product_id = ? AND v.variant_id IS NULL ORDER BY a.display_order
                """, rs -> {
            values.put(rs.getString("slug"), rs.getObject("value_number") != null
                    ? rs.getObject("value_number") : rs.getString("value_text"));
        }, productId);
        return values;
    }

    // Variants

    public VariantResponse createVariant(UUID productId, VariantRequest request) {
        ensureProduct(productId);
        validateVariant(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO product_variants (id, product_id, sku, name, price_override, attributes, image_url, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, NOW(), NOW())
                """, id, productId, request.sku().trim(), request.name().trim(), request.priceOverride(),
                json(request.attributes() == null ? Map.of() : request.attributes()), blankToNull(request.imageUrl()),
                request.status() == null ? "ACTIVE" : request.status().trim().toUpperCase(Locale.ROOT));
        return getVariant(id);
    }

    public VariantResponse updateVariant(UUID variantId, VariantRequest request) {
        VariantResponse existing = getVariant(variantId);
        validateVariant(request);
        jdbc.update("""
                UPDATE product_variants SET sku = ?, name = ?, price_override = ?, attributes = CAST(? AS jsonb),
                    image_url = ?, status = ?, updated_at = NOW() WHERE id = ?
                """, request.sku().trim(), request.name().trim(), request.priceOverride(),
                json(request.attributes() == null ? Map.of() : request.attributes()), blankToNull(request.imageUrl()),
                request.status() == null ? existing.status() : request.status().trim().toUpperCase(Locale.ROOT), variantId);
        return getVariant(variantId);
    }

    public List<VariantResponse> listVariants(UUID productId) {
        ensureProduct(productId);
        return jdbc.query("SELECT * FROM product_variants WHERE product_id = ? ORDER BY name",
                (rs, n) -> CatalogExtMapper.mapVariant(rs), productId);
    }

    public VariantResponse getVariant(UUID variantId) {
        List<VariantResponse> rows = jdbc.query("SELECT * FROM product_variants WHERE id = ?",
                (rs, n) -> CatalogExtMapper.mapVariant(rs), variantId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "VARIANT_NOT_FOUND", "Product variant was not found.");
        }
        return rows.get(0);
    }

    // Media

    public ProductMediaResponse addMedia(UUID productId, ProductMediaRequest request) {
        ensureProduct(productId);
        if (request == null || blank(request.url())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Media URL is required.");
        }
        if (request.variantId() != null) {
            VariantResponse variant = getVariant(request.variantId());
            if (!variant.productId().equals(productId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VARIANT", "Variant belongs to another product.");
            }
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO product_media (id, product_id, variant_id, url, media_type, alt_text, display_order, primary_media, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, productId, request.variantId(), request.url().trim(),
                request.mediaType() == null ? "IMAGE" : request.mediaType().trim().toUpperCase(Locale.ROOT),
                blankToNull(request.altText()), request.displayOrder() == null ? 0 : request.displayOrder(),
                Boolean.TRUE.equals(request.primaryMedia()));
        if (Boolean.TRUE.equals(request.primaryMedia())) {
            jdbc.update("UPDATE product_media SET primary_media = FALSE WHERE product_id = ? AND id <> ?", productId, id);
        }
        return getMedia(id);
    }

    public List<ProductMediaResponse> listMedia(UUID productId) {
        ensureProduct(productId);
        return jdbc.query("SELECT * FROM product_media WHERE product_id = ? ORDER BY display_order, created_at",
                (rs, n) -> CatalogExtMapper.mapMedia(rs), productId);
    }

    public ProductMediaResponse setPrimaryMedia(UUID productId, UUID mediaId) {
        ProductMediaResponse media = getMedia(mediaId);
        if (!media.productId().equals(productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA", "Media belongs to another product.");
        }
        jdbc.update("UPDATE product_media SET primary_media = FALSE WHERE product_id = ?", productId);
        jdbc.update("UPDATE product_media SET primary_media = TRUE WHERE id = ?", mediaId);
        return getMedia(mediaId);
    }

    public void deleteMedia(UUID productId, UUID mediaId) {
        ProductMediaResponse media = getMedia(mediaId);
        if (!media.productId().equals(productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA", "Media belongs to another product.");
        }
        jdbc.update("DELETE FROM product_media WHERE id = ?", mediaId);
    }

    public ProductMediaResponse getMedia(UUID mediaId) {
        List<ProductMediaResponse> rows = jdbc.query("SELECT * FROM product_media WHERE id = ?",
                (rs, n) -> CatalogExtMapper.mapMedia(rs), mediaId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Product media was not found.");
        }
        return rows.get(0);
    }

    // Search

    public PageResponse<SearchProductResponse> search(SearchRequest request) {
        int size = Math.max(1, Math.min(request == null || request.size() == null ? 20 : request.size(), 100));
        int page = Math.max(0, request == null || request.page() == null ? 0 : request.page());
        StringBuilder where = new StringBuilder(" WHERE p.status = 'ACTIVE'");
        List<Object> params = new ArrayList<>();
        if (request != null) {
            if (!blank(request.query())) {
                String like = "%" + request.query().trim().toLowerCase(Locale.ROOT) + "%";
                where.append(" AND (LOWER(p.name) LIKE ? OR LOWER(p.brand) LIKE ? OR LOWER(p.category) LIKE ? OR LOWER(p.sku) LIKE ? OR LOWER(COALESCE(p.model, '')) LIKE ?)");
                params.add(like); params.add(like); params.add(like); params.add(like); params.add(like);
            }
            if (!blank(request.category())) {
                where.append(" AND LOWER(p.category) = LOWER(?)");
                params.add(request.category().trim());
            }
            if (!blank(request.brand())) {
                where.append(" AND LOWER(p.brand) = LOWER(?)");
                params.add(request.brand().trim());
            }
            if (!blank(request.model())) {
                where.append(" AND LOWER(COALESCE(p.model, '')) = LOWER(?)");
                params.add(request.model().trim());
            }
            if (!blank(request.productType())) {
                where.append(" AND UPPER(p.product_type) = UPPER(?)");
                params.add(request.productType().trim());
            }
            if (request.priceMin() != null) {
                where.append(" AND p.price >= ?");
                params.add(request.priceMin());
            }
            if (request.priceMax() != null) {
                where.append(" AND p.price <= ?");
                params.add(request.priceMax());
            }
            if (request.discountMin() != null) {
                where.append(" AND p.compare_price IS NOT NULL AND p.compare_price > p.price AND ROUND(((p.compare_price - p.price) / p.compare_price) * 100, 2) >= ?");
                params.add(request.discountMin());
            }
            if (request.discountMax() != null) {
                where.append(" AND (p.compare_price IS NULL OR p.compare_price <= p.price OR ROUND(((p.compare_price - p.price) / p.compare_price) * 100, 2) <= ?)");
                params.add(request.discountMax());
            }
            if (request.featured() != null) {
                where.append(" AND p.featured = ?");
                params.add(request.featured());
            }
            if (!blank(request.variantSku())) {
                where.append(" AND EXISTS (SELECT 1 FROM product_variants v WHERE v.product_id = p.id AND LOWER(v.sku) = LOWER(?) AND v.status = 'ACTIVE')");
                params.add(request.variantSku().trim());
            }
            if (request.attributes() != null) {
                for (Map.Entry<String, String> entry : request.attributes().entrySet()) {
                    if (blank(entry.getKey()) || blank(entry.getValue())) {
                        continue;
                    }
                    where.append("""
                         AND EXISTS (SELECT 1 FROM product_attribute_values av
                           JOIN product_attributes a ON a.id = av.attribute_id
                           WHERE av.product_id = p.id AND av.variant_id IS NULL
                             AND (LOWER(a.slug) = LOWER(?) OR LOWER(a.name) = LOWER(?))
                             AND LOWER(COALESCE(av.value_text, CAST(av.value_number AS TEXT))) = LOWER(?))
                        """);
                    params.add(entry.getKey().trim());
                    params.add(entry.getKey().trim());
                    params.add(entry.getValue().trim());
                }
            }
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products p" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        String sort = request == null || blank(request.sort()) ? "featured" : request.sort();
        String orderBy = switch (sort) {
            case "priceAsc" -> " ORDER BY p.price ASC, p.name ASC";
            case "priceDesc" -> " ORDER BY p.price DESC, p.name ASC";
            case "discount" -> " ORDER BY CASE WHEN p.compare_price IS NULL OR p.compare_price <= p.price THEN 0 ELSE (p.compare_price - p.price) / p.compare_price END DESC, p.name ASC";
            case "name" -> " ORDER BY p.name ASC";
            case "newest" -> " ORDER BY p.created_at DESC, p.name ASC";
            default -> " ORDER BY p.featured DESC, p.name ASC";
        };
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add(page * size);
        List<SearchProductResponse> content = jdbc.query(
                "SELECT p.* FROM catalog_products p" + where + orderBy + " LIMIT ? OFFSET ?",
                (rs, n) -> CatalogExtMapper.mapSearchProduct(rs), pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageResponse<>(content, page, size, totalElements, totalPages,
                page == 0, totalPages == 0 || page >= totalPages - 1);
    }

    // Recommendations rules

    public RecommendationRuleResponse createRule(RecommendationRuleRequest request) {
        if (request == null || blank(request.name()) || blank(request.ruleType())
                || !RULE_TYPES.contains(request.ruleType().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Valid rule name and type are required.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO recommendation_rules (id, name, rule_type, priority, active, parameters, created_at, updated_at)
                VALUES (?, ?, ?, ?, TRUE, CAST(? AS jsonb), NOW(), NOW())
                """, id, request.name().trim(), request.ruleType().trim().toUpperCase(Locale.ROOT),
                request.priority() == null ? 0 : request.priority(), json(request.parameters() == null ? Map.of() : request.parameters()));
        return getRule(id);
    }

    public List<RecommendationRuleResponse> listRules() {
        return jdbc.query("SELECT * FROM recommendation_rules ORDER BY priority DESC, name",
                (rs, n) -> CatalogExtMapper.mapRule(rs));
    }

    public RecommendationRuleResponse setRuleActive(UUID id, boolean active) {
        getRule(id);
        jdbc.update("UPDATE recommendation_rules SET active = ?, updated_at = NOW() WHERE id = ?", active, id);
        return getRule(id);
    }

    public RecommendationRuleResponse getRule(UUID id) {
        List<RecommendationRuleResponse> rows = jdbc.query("SELECT * FROM recommendation_rules WHERE id = ?",
                (rs, n) -> CatalogExtMapper.mapRule(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RULE_NOT_FOUND", "Recommendation rule was not found.");
        }
        return rows.get(0);
    }

    // Recommendations

    public List<SearchProductResponse> homepageRecommendations(int limit) {
        int safe = Math.max(1, Math.min(limit, 50));
        boolean featuredRule = hasActiveRule("FEATURED_FIRST");
        return jdbc.query("""
                SELECT * FROM catalog_products WHERE status = 'ACTIVE'
                ORDER BY (CASE WHEN ? AND featured THEN 0 ELSE 1 END), featured DESC, created_at DESC
                LIMIT ?
                """, (rs, n) -> CatalogExtMapper.mapSearchProduct(rs), featuredRule, safe);
    }

    public List<SearchProductResponse> productRecommendations(UUID productId, int limit) {
        int safe = Math.max(1, Math.min(limit, 50));
        List<Map<String, Object>> base = jdbc.queryForList(
                "SELECT category, brand, price FROM catalog_products WHERE id = ? AND status = 'ACTIVE'", productId);
        if (base.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        String category = String.valueOf(base.get(0).get("category"));
        String brand = String.valueOf(base.get(0).get("brand"));
        BigDecimal price = (BigDecimal) base.get(0).get("price");
        boolean sameCategory = hasActiveRule("SAME_CATEGORY");
        boolean sameBrand = hasActiveRule("SAME_BRAND");
        boolean priceNear = hasActiveRule("PRICE_NEAR");
        boolean featured = hasActiveRule("FEATURED_FIRST");
        String sql = """
                SELECT p.* FROM catalog_products p
                WHERE p.status = 'ACTIVE' AND p.id <> ?
                ORDER BY
                  (CASE WHEN ? AND LOWER(p.category) = LOWER(?) THEN 0 ELSE 1 END),
                  (CASE WHEN ? AND LOWER(p.brand) = LOWER(?) THEN 0 ELSE 1 END),
                  (CASE WHEN ? THEN ABS(p.price - ?) ELSE 0 END),
                  (CASE WHEN ? AND p.featured THEN 0 ELSE 1 END),
                  p.featured DESC, p.name ASC
                LIMIT ?
                """;
        return jdbc.query(sql, (rs, n) -> CatalogExtMapper.mapSearchProduct(rs), productId, sameCategory, category,
                sameBrand, brand, priceNear, price == null ? BigDecimal.ZERO : price, featured, safe);
    }

    public List<SearchProductResponse> cartRecommendations(List<UUID> productIds, int limit) {
        int safe = Math.max(1, Math.min(limit, 50));
        if (productIds == null || productIds.isEmpty()) {
            return homepageRecommendations(safe);
        }
        String placeholders = String.join(",", productIds.stream().map(id -> "?").toList());
        String sql = "SELECT p.* FROM catalog_products p WHERE p.status = 'ACTIVE' AND p.id NOT IN (" + placeholders + ") "
                + "AND p.category IN (SELECT DISTINCT category FROM catalog_products WHERE id IN (" + placeholders + ")) "
                + "ORDER BY p.featured DESC, p.price ASC LIMIT ?";
        List<Object> params = new ArrayList<>(productIds);
        params.addAll(productIds);
        params.add(safe);
        return jdbc.query(sql, (rs, n) -> CatalogExtMapper.mapSearchProduct(rs), params.toArray());
    }

    // Helpers

    public void ensureProduct(UUID id) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products WHERE id = ?", Long.class, id);
        if (count == null || count == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
    }

    public boolean hasActiveRule(String type) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM recommendation_rules WHERE active = TRUE AND rule_type = ?", Long.class, type);
        return count != null && count > 0;
    }

    private void validateVariant(VariantRequest request) {
        if (request == null || blank(request.sku()) || blank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Variant SKU and name are required.");
        }
        if (request.priceOverride() != null && request.priceOverride().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRICE", "Variant price cannot be negative.");
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "JSON payload is invalid.");
        }
    }

    private String blankToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
