package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.dto.request.ProductRequest;
import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.entity.CatalogProduct;
import com.revocart.catalogsearch.mapper.CatalogMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Repository
public class CatalogRepository {

    private final EntityManager em;
    private final CatalogProductRepository productRepository;

    public CatalogRepository(EntityManager em, CatalogProductRepository productRepository) {
        this.em = em;
        this.productRepository = productRepository;
    }

    public PageResponse<ProductResponse> list(String query, String category, String brand,
                                             String productType, String status, String sort,
                                             int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(name) LIKE ? OR LOWER(brand) LIKE ? OR LOWER(category) LIKE ? OR LOWER(sku) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND LOWER(category) = LOWER(?)");
            params.add(category.trim());
        }
        if (brand != null && !brand.isBlank()) {
            where.append(" AND LOWER(brand) = LOWER(?)");
            params.add(brand.trim());
        }
        if (productType != null && !productType.isBlank()) {
            where.append(" AND UPPER(product_type) = UPPER(?)");
            params.add(productType.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND UPPER(status) = UPPER(?)");
            params.add(status.trim());
        }

        Query countQuery = em.createNativeQuery("SELECT COUNT(*) FROM catalog_products" + where);
        for (int i = 0; i < params.size(); i++) {
            countQuery.setParameter(i + 1, params.get(i));
        }
        Object totalObj = countQuery.getSingleResult();
        long totalElements = totalObj == null ? 0 : ((Number) totalObj).longValue();

        String orderBy = switch (sort == null ? "featured" : sort) {
            case "priceAsc" -> " ORDER BY price ASC, name ASC";
            case "priceDesc" -> " ORDER BY price DESC, name ASC";
            case "name" -> " ORDER BY name ASC";
            case "newest" -> " ORDER BY created_at DESC, name ASC";
            default -> " ORDER BY featured DESC, name ASC";
        };
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        Query pageQuery = em.createNativeQuery("SELECT * FROM catalog_products" + where + orderBy + " LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) {
            pageQuery.setParameter(i + 1, pageParams.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> rows = pageQuery.getResultList();
        List<ProductResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(CatalogMapper.mapProduct(t));
        }
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    public ProductResponse findById(UUID id) {
        Query q = em.createNativeQuery("SELECT * FROM catalog_products WHERE id = ?", Tuple.class);
        q.setParameter(1, id);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        return CatalogMapper.mapProduct(rows.get(0));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        UUID id = UUID.randomUUID();
        String currency = request.currency() == null || request.currency().isBlank()
                ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT);
        String status = request.status() == null || request.status().isBlank()
                ? "ACTIVE" : request.status().trim().toUpperCase(Locale.ROOT);
        em.createNativeQuery("""
                INSERT INTO catalog_products
                    (id, sku, name, brand, category, description, product_type, price, currency,
                     image_url, specs, status, featured, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, id)
                .setParameter(2, request.sku().trim())
                .setParameter(3, request.name().trim())
                .setParameter(4, request.brand().trim())
                .setParameter(5, request.category().trim())
                .setParameter(6, request.description().trim())
                .setParameter(7, request.productType().trim().toUpperCase(Locale.ROOT))
                .setParameter(8, request.price())
                .setParameter(9, currency)
                .setParameter(10, blankToNull(request.imageUrl()))
                .setParameter(11, blankToNull(request.specs()))
                .setParameter(12, status)
                .setParameter(13, request.featured() != null && request.featured())
                .executeUpdate();
        return findById(id);
    }

    @Transactional
    public ProductResponse update(UUID id, ProductRequest request) {
        String currency = request.currency() == null || request.currency().isBlank()
                ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT);
        String status = request.status() == null || request.status().isBlank()
                ? "ACTIVE" : request.status().trim().toUpperCase(Locale.ROOT);
        em.createNativeQuery("""
                UPDATE catalog_products
                SET sku = ?, name = ?, brand = ?, category = ?, description = ?, product_type = ?,
                    price = ?, currency = ?, image_url = ?, specs = ?, status = ?,
                    featured = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, request.sku().trim())
                .setParameter(2, request.name().trim())
                .setParameter(3, request.brand().trim())
                .setParameter(4, request.category().trim())
                .setParameter(5, request.description().trim())
                .setParameter(6, request.productType().trim().toUpperCase(Locale.ROOT))
                .setParameter(7, request.price())
                .setParameter(8, currency)
                .setParameter(9, blankToNull(request.imageUrl()))
                .setParameter(10, blankToNull(request.specs()))
                .setParameter(11, status)
                .setParameter(12, request.featured() != null && request.featured())
                .setParameter(13, id)
                .executeUpdate();
        return findById(id);
    }

    public List<FacetResponse> categories() {
        Query q = em.createNativeQuery("SELECT category AS name, COUNT(*) AS product_count FROM catalog_products GROUP BY category ORDER BY category", Tuple.class);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<FacetResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogMapper.mapFacet(t));
        }
        return out;
    }

    public List<FacetResponse> brands() {
        Query q = em.createNativeQuery("SELECT brand AS name, COUNT(*) AS product_count FROM catalog_products GROUP BY brand ORDER BY brand", Tuple.class);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<FacetResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CatalogMapper.mapFacet(t));
        }
        return out;
    }

    public Map<String, Object> stats() {
        Long total = singleCount("SELECT COUNT(*) FROM catalog_products");
        Long active = singleCount("SELECT COUNT(*) FROM catalog_products WHERE status = 'ACTIVE'");
        Long newCount = singleCount("SELECT COUNT(*) FROM catalog_products WHERE product_type = 'NEW'");
        Long refurbished = singleCount("SELECT COUNT(*) FROM catalog_products WHERE product_type = 'REFURBISHED'");
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("totalProducts", total == null ? 0 : total);
        m.put("activeProducts", active == null ? 0 : active);
        m.put("newProducts", newCount == null ? 0 : newCount);
        m.put("refurbishedProducts", refurbished == null ? 0 : refurbished);
        return m;
    }

    public boolean exists(UUID id) {
        Long count = singleCount("SELECT COUNT(*) FROM catalog_products WHERE id = ?", id);
        return count != null && count > 0;
    }

    private Long singleCount(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
