package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.dto.response.WishlistItemResponse;
import com.revocart.catalogsearch.entity.WishlistItem;
import com.revocart.catalogsearch.exception.ApiException;
import com.revocart.catalogsearch.mapper.WishlistMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Repository
public class WishlistRepository {

    private final EntityManager em;
    private final WishlistItemJpaRepository wishlistItemRepository;

    public WishlistRepository(EntityManager em, WishlistItemJpaRepository wishlistItemRepository) {
        this.em = em;
        this.wishlistItemRepository = wishlistItemRepository;
    }

    public List<WishlistItemResponse> list(UUID userId) {
        Query q = em.createNativeQuery("""
                SELECT p.id AS product_id, p.sku, p.name, p.brand, p.category, p.description,
                       p.product_type, p.price, p.currency, p.image_url, p.specs, p.status, p.featured,
                       w.created_at AS saved_at
                FROM wishlist_items w
                JOIN catalog_products p ON p.id = w.product_id
                WHERE w.user_id = ? AND p.status = 'ACTIVE'
                ORDER BY w.created_at DESC, p.name ASC
                """, Tuple.class);
        q.setParameter(1, userId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<WishlistItemResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(WishlistMapper.mapItem(t));
        }
        return out;
    }

    @Transactional
    public WishlistItemResponse add(UUID userId, UUID productId) {
        if (productId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Product is required.");
        }
        Query sq = em.createNativeQuery("SELECT status FROM catalog_products WHERE id = ?");
        sq.setParameter(1, productId);
        @SuppressWarnings("unchecked")
        List<Object> statuses = sq.getResultList();
        if (statuses.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        if (!"ACTIVE".equalsIgnoreCase(String.valueOf(statuses.get(0)))) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE",
                    "Only active products can be saved to the wishlist.");
        }
        em.createNativeQuery("""
                INSERT INTO wishlist_items (id, user_id, product_id, created_at)
                VALUES (?, ?, ?, NOW())
                ON CONFLICT (user_id, product_id) DO NOTHING
                """)
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, userId)
                .setParameter(3, productId)
                .executeUpdate();
        return findItem(userId, productId);
    }

    @Transactional
    public void remove(UUID userId, UUID productId) {
        if (productId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Product is required.");
        }
        em.createNativeQuery("DELETE FROM wishlist_items WHERE user_id = ? AND product_id = ?")
                .setParameter(1, userId).setParameter(2, productId).executeUpdate();
    }

    public WishlistItemResponse findItem(UUID userId, UUID productId) {
        Query q = em.createNativeQuery("""
                SELECT p.id AS product_id, p.sku, p.name, p.brand, p.category, p.description,
                       p.product_type, p.price, p.currency, p.image_url, p.specs, p.status, p.featured,
                       w.created_at AS saved_at
                FROM wishlist_items w
                JOIN catalog_products p ON p.id = w.product_id
                WHERE w.user_id = ? AND w.product_id = ?
                """, Tuple.class);
        q.setParameter(1, userId);
        q.setParameter(2, productId);
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "WISHLIST_ITEM_NOT_FOUND",
                    "Wishlist item was not found.");
        }
        return WishlistMapper.mapItem(rows.get(0));
    }
}