package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.response.AttributeResponse;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.dto.response.RecommendationRuleResponse;
import com.revocart.catalogsearch.dto.response.SearchProductResponse;
import com.revocart.catalogsearch.dto.response.VariantResponse;

import jakarta.persistence.Tuple;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class CatalogExtMapper {

    private CatalogExtMapper() {
    }

    public static AttributeResponse mapAttribute(Tuple t) {
        return new AttributeResponse(t.get("id", UUID.class), t.get("name", String.class), t.get("slug", String.class),
                t.get("data_type", String.class), t.get("unit", String.class),
                Boolean.TRUE.equals(t.get("filterable", Boolean.class)),
                ((Number) t.get("display_order")).intValue(),
                Boolean.TRUE.equals(t.get("active", Boolean.class)));
    }

    public static VariantResponse mapVariant(Tuple t) {
        return new VariantResponse(t.get("id", UUID.class), t.get("product_id", UUID.class),
                t.get("sku", String.class), t.get("name", String.class), t.get("price_override", BigDecimal.class),
                parseMap(string(t.get("attributes"))), t.get("image_url", String.class), t.get("status", String.class),
                instant(ts(t.get("created_at"))), instant(ts(t.get("updated_at"))));
    }

    public static ProductMediaResponse mapMedia(Tuple t) {
        return new ProductMediaResponse(t.get("id", UUID.class), t.get("product_id", UUID.class),
                t.get("variant_id", UUID.class), t.get("url", String.class), t.get("media_type", String.class),
                t.get("alt_text", String.class), ((Number) t.get("display_order")).intValue(),
                Boolean.TRUE.equals(t.get("primary_media", Boolean.class)));
    }

    public static RecommendationRuleResponse mapRule(Tuple t) {
        return new RecommendationRuleResponse(t.get("id", UUID.class), t.get("name", String.class),
                t.get("rule_type", String.class), ((Number) t.get("priority")).intValue(),
                Boolean.TRUE.equals(t.get("active", Boolean.class)),
                parseMap(string(t.get("parameters"))), instant(ts(t.get("created_at"))),
                instant(ts(t.get("updated_at"))));
    }

    public static SearchProductResponse mapSearchProduct(Tuple t) {
        BigDecimal price = t.get("price", BigDecimal.class);
        BigDecimal compare = t.get("compare_price", BigDecimal.class);
        BigDecimal discount = null;
        if (compare != null && compare.compareTo(BigDecimal.ZERO) > 0 && compare.compareTo(price) > 0) {
            discount = compare.subtract(price).multiply(BigDecimal.valueOf(100))
                    .divide(compare, 2, java.math.RoundingMode.HALF_UP);
        }
        return new SearchProductResponse(t.get("id", UUID.class), t.get("sku", String.class), t.get("name", String.class),
                t.get("brand", String.class), t.get("category", String.class), t.get("model", String.class),
                t.get("description", String.class), t.get("product_type", String.class), price, compare, discount,
                t.get("currency", String.class), t.get("image_url", String.class),
                Boolean.TRUE.equals(t.get("featured", Boolean.class)), t.get("status", String.class));
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            Object value = objectMapper.readValue(json, Map.class);
            return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private static String string(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Timestamp ts(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp ts) return ts;
        if (o instanceof java.time.OffsetDateTime odt) return Timestamp.from(odt.toInstant());
        if (o instanceof Instant i) return Timestamp.from(i);
        return null;
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}