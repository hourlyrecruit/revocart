package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

public final class CatalogMapper {

    private CatalogMapper() {
    }

    public static ProductResponse mapProduct(ResultSet rs) throws SQLException {
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        return new ProductResponse(
                rs.getObject("id", UUID.class),
                rs.getString("sku"),
                rs.getString("name"),
                rs.getString("brand"),
                rs.getString("category"),
                rs.getString("description"),
                rs.getString("product_type"),
                rs.getBigDecimal("price"),
                rs.getString("currency"),
                rs.getString("image_url"),
                rs.getString("specs"),
                rs.getString("status"),
                rs.getBoolean("featured"),
                created == null ? null : created.toInstant(),
                updated == null ? null : updated.toInstant()
        );
    }

    public static FacetResponse mapFacet(ResultSet rs) throws SQLException {
        return new FacetResponse(rs.getString("name"), rs.getLong("product_count"));
    }
}
