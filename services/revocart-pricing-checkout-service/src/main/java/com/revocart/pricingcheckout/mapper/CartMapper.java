package com.revocart.pricingcheckout.mapper;

import com.revocart.pricingcheckout.dto.response.CartItemResponse;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

public final class CartMapper {

    private CartMapper() {
    }

    public static CartItemResponse mapCartItem(ResultSet rs) throws SQLException {
        BigDecimal unitPrice = rs.getBigDecimal("unit_price");
        int quantity = rs.getInt("quantity");
        return new CartItemResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class),
                rs.getString("sku"),
                rs.getString("name"),
                rs.getString("brand"),
                rs.getString("image_url"),
                rs.getString("product_type"),
                unitPrice,
                rs.getString("currency"),
                quantity,
                unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, java.math.RoundingMode.HALF_UP)
        );
    }
}
