package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.response.WishlistItemResponse;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

public final class WishlistMapper {

    private WishlistMapper() {
    }

    public static WishlistItemResponse mapItem(ResultSet rs) throws SQLException {
        Timestamp created = rs.getTimestamp("saved_at");
        return new WishlistItemResponse(
                rs.getObject("product_id", UUID.class),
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
                created == null ? null : created.toInstant()
        );
    }
}
