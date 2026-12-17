package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.response.WishlistItemResponse;

import jakarta.persistence.Tuple;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

public final class WishlistMapper {

    private WishlistMapper() {
    }

    public static WishlistItemResponse mapItem(Tuple t) {
        Object saved = t.get("saved_at");
        Instant created = null;
        if (saved instanceof Timestamp ts) created = ts.toInstant();
        else if (saved instanceof java.time.OffsetDateTime odt) created = odt.toInstant();
        else if (saved instanceof Instant i) created = i;
        return new WishlistItemResponse(
                t.get("product_id", UUID.class),
                t.get("sku", String.class),
                t.get("name", String.class),
                t.get("brand", String.class),
                t.get("category", String.class),
                t.get("description", String.class),
                t.get("product_type", String.class),
                t.get("price", java.math.BigDecimal.class),
                t.get("currency", String.class),
                t.get("image_url", String.class),
                t.get("specs", String.class),
                t.get("status", String.class),
                Boolean.TRUE.equals(t.get("featured", Boolean.class)),
                created
        );
    }
}