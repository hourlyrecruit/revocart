package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.dto.response.WishlistItemResponse;
import com.revocart.catalogsearch.exception.ApiException;
import com.revocart.catalogsearch.mapper.WishlistMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class WishlistRepository {

    private final JdbcTemplate jdbc;

    public WishlistRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<WishlistItemResponse> list(UUID userId) {
        return jdbc.query("""
                SELECT p.id AS product_id, p.sku, p.name, p.brand, p.category, p.description,
                       p.product_type, p.price, p.currency, p.image_url, p.specs, p.status, p.featured,
                       w.created_at AS saved_at
                FROM wishlist_items w
                JOIN catalog_products p ON p.id = w.product_id
                WHERE w.user_id = ? AND p.status = 'ACTIVE'
                ORDER BY w.created_at DESC, p.name ASC
                """, (rs, n) -> WishlistMapper.mapItem(rs), userId);
    }

    public WishlistItemResponse add(UUID userId, UUID productId) {
        if (productId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Product is required.");
        }
        List<String> statuses = jdbc.query(
                "SELECT status FROM catalog_products WHERE id = ?",
                (rs, n) -> rs.getString("status"), productId);
        if (statuses.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        if (!"ACTIVE".equalsIgnoreCase(statuses.get(0))) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE",
                    "Only active products can be saved to the wishlist.");
        }
        jdbc.update("""
                INSERT INTO wishlist_items (id, user_id, product_id, created_at)
                VALUES (?, ?, ?, NOW())
                ON CONFLICT (user_id, product_id) DO NOTHING
                """, UUID.randomUUID(), userId, productId);
        return findItem(userId, productId);
    }

    public void remove(UUID userId, UUID productId) {
        if (productId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Product is required.");
        }
        jdbc.update("DELETE FROM wishlist_items WHERE user_id = ? AND product_id = ?", userId, productId);
    }

    public WishlistItemResponse findItem(UUID userId, UUID productId) {
        List<WishlistItemResponse> rows = jdbc.query("""
                SELECT p.id AS product_id, p.sku, p.name, p.brand, p.category, p.description,
                       p.product_type, p.price, p.currency, p.image_url, p.specs, p.status, p.featured,
                       w.created_at AS saved_at
                FROM wishlist_items w
                JOIN catalog_products p ON p.id = w.product_id
                WHERE w.user_id = ? AND w.product_id = ?
                """, (rs, n) -> WishlistMapper.mapItem(rs), userId, productId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WISHLIST_ITEM_NOT_FOUND",
                    "Wishlist item was not found.");
        }
        return rows.get(0);
    }
}
