package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.response.AttributeResponse;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.dto.response.RecommendationRuleResponse;
import com.revocart.catalogsearch.dto.response.SearchProductResponse;
import com.revocart.catalogsearch.dto.response.VariantResponse;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.ObjectMapper;

public final class CatalogExtMapper {

    private CatalogExtMapper() {
    }

    public static AttributeResponse mapAttribute(ResultSet rs) throws SQLException {
        return new AttributeResponse(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("slug"),
                rs.getString("data_type"), rs.getString("unit"), rs.getBoolean("filterable"),
                rs.getInt("display_order"), rs.getBoolean("active"));
    }

    public static VariantResponse mapVariant(ResultSet rs) throws SQLException {
        return new VariantResponse(rs.getObject("id", UUID.class), rs.getObject("product_id", UUID.class),
                rs.getString("sku"), rs.getString("name"), rs.getBigDecimal("price_override"),
                parseMap(rs.getString("attributes")), rs.getString("image_url"), rs.getString("status"),
                instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at")));
    }

    public static ProductMediaResponse mapMedia(ResultSet rs) throws SQLException {
        return new ProductMediaResponse(rs.getObject("id", UUID.class), rs.getObject("product_id", UUID.class),
                rs.getObject("variant_id", UUID.class), rs.getString("url"), rs.getString("media_type"),
                rs.getString("alt_text"), rs.getInt("display_order"), rs.getBoolean("primary_media"));
    }

    public static RecommendationRuleResponse mapRule(ResultSet rs) throws SQLException {
        return new RecommendationRuleResponse(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("rule_type"), rs.getInt("priority"), rs.getBoolean("active"),
                parseMap(rs.getString("parameters")), instant(rs.getTimestamp("created_at")),
                instant(rs.getTimestamp("updated_at")));
    }

    public static SearchProductResponse mapSearchProduct(ResultSet rs) throws SQLException {
        BigDecimal price = rs.getBigDecimal("price");
        BigDecimal compare = rs.getBigDecimal("compare_price");
        BigDecimal discount = null;
        if (compare != null && compare.compareTo(BigDecimal.ZERO) > 0 && compare.compareTo(price) > 0) {
            discount = compare.subtract(price).multiply(BigDecimal.valueOf(100))
                    .divide(compare, 2, java.math.RoundingMode.HALF_UP);
        }
        return new SearchProductResponse(rs.getObject("id", UUID.class), rs.getString("sku"), rs.getString("name"),
                rs.getString("brand"), rs.getString("category"), rs.getString("model"), rs.getString("description"),
                rs.getString("product_type"), price, compare, discount, rs.getString("currency"),
                rs.getString("image_url"), rs.getBoolean("featured"), rs.getString("status"));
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

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
