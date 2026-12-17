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
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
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

    private final EntityManager em;
    private final ObjectMapper objectMapper;

    public CatalogExtRepository(EntityManager em, ObjectMapper objectMapper) {
        this.em = em;
        this.objectMapper = objectMapper;
    }

    // Attributes

    @Transactional
    public AttributeResponse createAttribute(AttributeRequest request) {
        if (request == null || blank(request.name()) || blank(request.slug())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Attribute name and slug are required.");
        }
        String dataType = request.dataType() == null ? "TEXT" : request.dataType().trim().toUpperCase(Locale.ROOT);
        if (!DATA_TYPES.contains(dataType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATA_TYPE", "Data type must be TEXT, NUMBER or BOOLEAN.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO product_attributes (id, name, slug, data_type, unit, filterable, display_order, active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.name().trim())
                .setParameter(3, request.slug().trim().toLowerCase(Locale.ROOT))
                .setParameter(4, dataType)
                .setParameter(5, blankToNull(request.unit()))
                .setParameter(6, request.filterable() == null || request.filterable())
                .setParameter(7, request.displayOrder() == null ? 0 : request.displayOrder())
                .executeUpdate();
        return getAttribute(id);
    }

    public List<AttributeResponse> listAttributes() {
        Query q = em.createNativeQuery("SELECT * FROM product_attributes ORDER BY display_order, name", Tuple.class);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<AttributeResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapAttribute(t));
        }
        return out;
    }

    public AttributeResponse getAttribute(UUID id) {
        Query q = em.createNativeQuery("SELECT * FROM product_attributes WHERE id = ?", Tuple.class);
        q.setParameter(1, id);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ATTRIBUTE_NOT_FOUND", "Attribute was not found.");
        }
        return CatalogExtMapper.mapAttribute(rows.get(0));
    }

    @Transactional
    public void setProductAttributeValues(UUID productId, Map<String, Object> values) {
        ensureProduct(productId);
        if (values == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Attribute values are required.");
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            Query q = em.createNativeQuery("SELECT * FROM product_attributes WHERE UPPER(slug) = UPPER(?) OR UPPER(name) = UPPER(?)", Tuple.class);
            q.setParameter(1, entry.getKey().trim());
            q.setParameter(2, entry.getKey().trim());
            @SuppressWarnings("unchecked")
            List<Tuple> attrRows = q.getResultList();
            List<AttributeResponse> attrs = new ArrayList<>();
            for (Tuple t : attrRows) {
                attrs.add(CatalogExtMapper.mapAttribute(t));
            }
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
            em.createNativeQuery("DELETE FROM product_attribute_values WHERE product_id = ? AND variant_id IS NULL AND attribute_id = ?")
                    .setParameter(1, productId).setParameter(2, attr.id()).executeUpdate();
            em.createNativeQuery("""
                    INSERT INTO product_attribute_values (id, product_id, variant_id, attribute_id, value_text, value_number, created_at)
                    VALUES (?, ?, NULL, ?, ?, ?, NOW())
                    """)
                    .setParameter(1, UUID.randomUUID())
                    .setParameter(2, productId)
                    .setParameter(3, attr.id())
                    .setParameter(4, text)
                    .setParameter(5, number)
                    .executeUpdate();
        }
    }

    public Map<String, Object> getProductAttributeValues(UUID productId) {
        ensureProduct(productId);
        Map<String, Object> values = new LinkedHashMap<>();
        Query q = em.createNativeQuery("""
                SELECT a.slug, v.value_text, v.value_number FROM product_attribute_values v
                JOIN product_attributes a ON a.id = v.attribute_id
                WHERE v.product_id = ? AND v.variant_id IS NULL ORDER BY a.display_order
                """, Tuple.class);
        q.setParameter(1, productId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        for (Tuple t : rows) {
            Object vn = t.get("value_number");
            values.put(t.get("slug", String.class), vn != null ? vn : t.get("value_text", String.class));
        }
        return values;
    }

    // Variants

    @Transactional
    public VariantResponse createVariant(UUID productId, VariantRequest request) {
        ensureProduct(productId);
        validateVariant(request);
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO product_variants (id, product_id, sku, name, price_override, attributes, image_url, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, productId)
                .setParameter(3, request.sku().trim())
                .setParameter(4, request.name().trim())
                .setParameter(5, request.priceOverride())
                .setParameter(6, json(request.attributes() == null ? Map.of() : request.attributes()))
                .setParameter(7, blankToNull(request.imageUrl()))
                .setParameter(8, request.status() == null ? "ACTIVE" : request.status().trim().toUpperCase(Locale.ROOT))
                .executeUpdate();
        return getVariant(id);
    }

    @Transactional
    public VariantResponse updateVariant(UUID variantId, VariantRequest request) {
        VariantResponse existing = getVariant(variantId);
        validateVariant(request);
        em.createNativeQuery("""
                UPDATE product_variants SET sku = ?, name = ?, price_override = ?, attributes = CAST(? AS jsonb),
                    image_url = ?, status = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, request.sku().trim())
                .setParameter(2, request.name().trim())
                .setParameter(3, request.priceOverride())
                .setParameter(4, json(request.attributes() == null ? Map.of() : request.attributes()))
                .setParameter(5, blankToNull(request.imageUrl()))
                .setParameter(6, request.status() == null ? existing.status() : request.status().trim().toUpperCase(Locale.ROOT))
                .setParameter(7, variantId)
                .executeUpdate();
        return getVariant(variantId);
    }

    public List<VariantResponse> listVariants(UUID productId) {
        ensureProduct(productId);
        Query q = em.createNativeQuery("SELECT * FROM product_variants WHERE product_id = ? ORDER BY name", Tuple.class);
        q.setParameter(1, productId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<VariantResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapVariant(t));
        }
        return out;
    }

    public VariantResponse getVariant(UUID variantId) {
        Query q = em.createNativeQuery("SELECT * FROM product_variants WHERE id = ?", Tuple.class);
        q.setParameter(1, variantId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "VARIANT_NOT_FOUND", "Product variant was not found.");
        }
        return CatalogExtMapper.mapVariant(rows.get(0));
    }

    // Media

    @Transactional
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
        em.createNativeQuery("""
                INSERT INTO product_media (id, product_id, variant_id, url, media_type, alt_text, display_order, primary_media, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, productId)
                .setParameter(3, request.variantId())
                .setParameter(4, request.url().trim())
                .setParameter(5, request.mediaType() == null ? "IMAGE" : request.mediaType().trim().toUpperCase(Locale.ROOT))
                .setParameter(6, blankToNull(request.altText()))
                .setParameter(7, request.displayOrder() == null ? 0 : request.displayOrder())
                .setParameter(8, Boolean.TRUE.equals(request.primaryMedia()))
                .executeUpdate();
        if (Boolean.TRUE.equals(request.primaryMedia())) {
            em.createNativeQuery("UPDATE product_media SET primary_media = FALSE WHERE product_id = ? AND id <> ?")
                    .setParameter(1, productId).setParameter(2, id).executeUpdate();
        }
        return getMedia(id);
    }

    public List<ProductMediaResponse> listMedia(UUID productId) {
        ensureProduct(productId);
        Query q = em.createNativeQuery("SELECT * FROM product_media WHERE product_id = ? ORDER BY display_order, created_at", Tuple.class);
        q.setParameter(1, productId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<ProductMediaResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapMedia(t));
        }
        return out;
    }

    @Transactional
    public ProductMediaResponse setPrimaryMedia(UUID productId, UUID mediaId) {
        ProductMediaResponse media = getMedia(mediaId);
        if (!media.productId().equals(productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA", "Media belongs to another product.");
        }
        em.createNativeQuery("UPDATE product_media SET primary_media = FALSE WHERE product_id = ?")
                .setParameter(1, productId).executeUpdate();
        em.createNativeQuery("UPDATE product_media SET primary_media = TRUE WHERE id = ?")
                .setParameter(1, mediaId).executeUpdate();
        return getMedia(mediaId);
    }

    @Transactional
    public void deleteMedia(UUID productId, UUID mediaId) {
        ProductMediaResponse media = getMedia(mediaId);
        if (!media.productId().equals(productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA", "Media belongs to another product.");
        }
        em.createNativeQuery("DELETE FROM product_media WHERE id = ?").setParameter(1, mediaId).executeUpdate();
    }

    public ProductMediaResponse getMedia(UUID mediaId) {
        Query q = em.createNativeQuery("SELECT * FROM product_media WHERE id = ?", Tuple.class);
        q.setParameter(1, mediaId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "Product media was not found.");
        }
        return CatalogExtMapper.mapMedia(rows.get(0));
    }

    // Search (read original search method fully first)

    private String whereClause(SearchRequest request, List<Object> params) {
        return "";
    }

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
        Query countQ = em.createNativeQuery("SELECT COUNT(*) FROM catalog_products p" + where);
        for (int i = 0; i < params.size(); i++) countQ.setParameter(i + 1, params.get(i));
        long totalElements = ((Number) countQ.getSingleResult()).longValue();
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
        Query pageQ = em.createNativeQuery("SELECT p.* FROM catalog_products p" + where + orderBy + " LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) pageQ.setParameter(i + 1, pageParams.get(i));
        @SuppressWarnings("unchecked")
        List<Tuple> rows = pageQ.getResultList();
        List<SearchProductResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(CatalogExtMapper.mapSearchProduct(t));
        }
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageResponse<>(content, page, size, totalElements, totalPages,
                page == 0, totalPages == 0 || page >= totalPages - 1);
    }

    // Rules

    @Transactional
    public RecommendationRuleResponse createRule(RecommendationRuleRequest request) {
        if (request == null || blank(request.name()) || blank(request.ruleType())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Rule name and type are required.");
        }
        String ruleType = request.ruleType().trim().toUpperCase(Locale.ROOT);
        if (!RULE_TYPES.contains(ruleType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RULE_TYPE", "Unsupported rule type.");
        }
        UUID id = UUID.randomUUID();
        String paramsJson;
        try {
            paramsJson = objectMapper.writeValueAsString(request.parameters() == null ? Map.of() : request.parameters());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid rule parameters.");
        }
        em.createNativeQuery("""
                INSERT INTO recommendation_rules (id, name, rule_type, priority, active, parameters, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.name().trim())
                .setParameter(3, ruleType)
                .setParameter(4, request.priority() == null ? 0 : request.priority())
                .setParameter(5, true)
                .setParameter(6, paramsJson)
                .executeUpdate();
        return getRule(id);
    }

    public List<RecommendationRuleResponse> listRules() {
        Query q = em.createNativeQuery("SELECT * FROM recommendation_rules ORDER BY priority DESC, name", Tuple.class);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<RecommendationRuleResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapRule(t));
        }
        return out;
    }

    @Transactional
    public RecommendationRuleResponse setRuleActive(UUID id, boolean active) {
        em.createNativeQuery("UPDATE recommendation_rules SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, id).executeUpdate();
        return getRule(id);
    }

    public RecommendationRuleResponse getRule(UUID id) {
        Query q = em.createNativeQuery("SELECT * FROM recommendation_rules WHERE id = ?", Tuple.class);
        q.setParameter(1, id);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RULE_NOT_FOUND", "Recommendation rule was not found.");
        }
        return CatalogExtMapper.mapRule(rows.get(0));
    }

    public List<SearchProductResponse> homepageRecommendations(int limit) {
        int safe = Math.max(1, Math.min(limit, 50));
        boolean hasFeaturedRule = hasActiveRule("FEATURED_FIRST");
        String sql = "SELECT p.* FROM catalog_products p WHERE p.status = 'ACTIVE' " +
                "ORDER BY " + (hasFeaturedRule ? "p.featured DESC, " : "") + "p.name ASC LIMIT ?";
        Query q = em.createNativeQuery(sql, Tuple.class);
        q.setParameter(1, safe);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<SearchProductResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapSearchProduct(t));
        }
        return out;
    }

    public List<SearchProductResponse> productRecommendations(UUID productId, int limit) {
        // fetch product category/brand/price
        Query pq = em.createNativeQuery("SELECT * FROM catalog_products WHERE id = ?", Tuple.class);
        pq.setParameter(1, productId);
        @SuppressWarnings("unchecked")
        List<Tuple> prows = pq.getResultList();
        if (prows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        Tuple p = prows.get(0);
        String category = p.get("category", String.class);
        String brand = p.get("brand", String.class);
        BigDecimal price = p.get("price", BigDecimal.class);
        boolean sameCategory = hasActiveRule("SAME_CATEGORY");
        boolean sameBrand = hasActiveRule("SAME_BRAND");
        boolean priceNear = hasActiveRule("PRICE_NEAR");
        boolean featured = hasActiveRule("FEATURED_FIRST");
        int safe = Math.max(1, Math.min(limit, 50));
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
        Query q = em.createNativeQuery(sql, Tuple.class);
        q.setParameter(1, productId);
        q.setParameter(2, sameCategory);
        q.setParameter(3, category);
        q.setParameter(4, sameBrand);
        q.setParameter(5, brand);
        q.setParameter(6, priceNear);
        q.setParameter(7, price == null ? BigDecimal.ZERO : price);
        q.setParameter(8, featured);
        q.setParameter(9, safe);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<SearchProductResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapSearchProduct(t));
        }
        return out;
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
        Query q = em.createNativeQuery(sql, Tuple.class);
        int idx = 1;
        for (UUID id : productIds) q.setParameter(idx++, id);
        for (UUID id : productIds) q.setParameter(idx++, id);
        q.setParameter(idx, safe);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<SearchProductResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogExtMapper.mapSearchProduct(t));
        }
        return out;
    }

    // Helpers

    public void ensureProduct(UUID id) {
        Query q = em.createNativeQuery("SELECT COUNT(*) FROM catalog_products WHERE id = ?");
        q.setParameter(1, id);
        Long count = ((Number) q.getSingleResult()).longValue();
        if (count == null || count == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
    }

    public boolean hasActiveRule(String type) {
        Query q = em.createNativeQuery("SELECT COUNT(*) FROM recommendation_rules WHERE active = TRUE AND rule_type = ?");
        q.setParameter(1, type);
        Long count = ((Number) q.getSingleResult()).longValue();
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
