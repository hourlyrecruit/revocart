package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;

import jakarta.persistence.Tuple;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

public final class CatalogMapper {

    private CatalogMapper() {
    }

    public static ProductResponse mapProduct(Tuple t) {
        Object createdObj = t.get("created_at");
        Object updatedObj = t.get("updated_at");
        Instant created = createdObj instanceof Timestamp ts ? ts.toInstant()
                : (createdObj instanceof java.time.OffsetDateTime odt ? odt.toInstant()
                : (createdObj instanceof Instant i ? i : null));
        Instant updated = updatedObj instanceof Timestamp ts ? ts.toInstant()
                : (updatedObj instanceof java.time.OffsetDateTime odt ? odt.toInstant()
                : (updatedObj instanceof Instant i ? i : null));
        return new ProductResponse(
                t.get("id", UUID.class),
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
                created,
                updated
        );
    }

    public static FacetResponse mapFacet(Tuple t) {
        return new FacetResponse(t.get("name", String.class), ((Number) t.get("product_count")).longValue());
    }
}