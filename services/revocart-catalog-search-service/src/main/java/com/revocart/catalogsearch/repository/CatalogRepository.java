package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.dto.request.ProductRequest;
import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.mapper.CatalogMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Repository
public class CatalogRepository {

    private final JdbcTemplate jdbc;

    public CatalogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;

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
        List<ProductResponse> content = jdbc.query(
                "SELECT * FROM catalog_products" + where + orderBy + " LIMIT ? OFFSET ?",
                (rs, rowNum) -> CatalogMapper.mapProduct(rs),
                pageParams.toArray()
        );
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    public ProductResponse findById(UUID id) {
        List<ProductResponse> rows = jdbc.query("SELECT * FROM catalog_products WHERE id = ?",
                (rs, rowNum) -> CatalogMapper.mapProduct(rs), id);
        if (rows.isEmpty()) {
            return null;
        }
        return rows.get(0);
    }

    public ProductResponse create(ProductRequest request) {
        UUID id = UUID.randomUUID();
        String currency = request.currency() == null || request.currency().isBlank()
                ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT);
        String status = request.status() == null || request.status().isBlank()
                ? "ACTIVE" : request.status().trim().toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO catalog_products
                    (id, sku, name, brand, category, description, product_type, price, currency,
                     image_url, specs, status, featured, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """,
                id, request.sku().trim(), request.name().trim(), request.brand().trim(), request.category().trim(),
                request.description().trim(), request.productType().trim().toUpperCase(Locale.ROOT),
                request.price(), currency,
                blankToNull(request.imageUrl()), blankToNull(request.specs()),
                status, request.featured() != null && request.featured());
        return findById(id);
    }

    public ProductResponse update(UUID id, ProductRequest request) {
        String currency = request.currency() == null || request.currency().isBlank()
                ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT);
        String status = request.status() == null || request.status().isBlank()
                ? "ACTIVE" : request.status().trim().toUpperCase(Locale.ROOT);
        jdbc.update("""
                UPDATE catalog_products
                SET sku = ?, name = ?, brand = ?, category = ?, description = ?, product_type = ?,
                    price = ?, currency = ?, image_url = ?, specs = ?, status = ?,
                    featured = ?, updated_at = NOW()
                WHERE id = ?
                """,
                request.sku().trim(), request.name().trim(), request.brand().trim(), request.category().trim(),
                request.description().trim(), request.productType().trim().toUpperCase(Locale.ROOT),
                request.price(), currency,
                blankToNull(request.imageUrl()), blankToNull(request.specs()),
                status, request.featured() != null && request.featured(), id);
        return findById(id);
    }

    public List<FacetResponse> categories() {
        return jdbc.query("""
                SELECT category AS name, COUNT(*) AS product_count
                FROM catalog_products WHERE status = 'ACTIVE'
                GROUP BY category ORDER BY category
                """, (rs, rowNum) -> CatalogMapper.mapFacet(rs));
    }

    public List<FacetResponse> brands() {
        return jdbc.query("""
                SELECT brand AS name, COUNT(*) AS product_count
                FROM catalog_products WHERE status = 'ACTIVE'
                GROUP BY brand ORDER BY brand
                """, (rs, rowNum) -> CatalogMapper.mapFacet(rs));
    }

    public Map<String, Object> stats() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products", Long.class);
        Long active = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products WHERE status = 'ACTIVE'", Long.class);
        Long newCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products WHERE product_type = 'NEW'", Long.class);
        Long refurbished = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products WHERE product_type = 'REFURBISHED'", Long.class);
        return Map.of(
                "totalProducts", total == null ? 0 : total,
                "activeProducts", active == null ? 0 : active,
                "newProducts", newCount == null ? 0 : newCount,
                "refurbishedProducts", refurbished == null ? 0 : refurbished
        );
    }

    public boolean exists(UUID id) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_products WHERE id = ?", Long.class, id);
        return count != null && count > 0;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
