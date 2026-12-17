package com.revocart.pricingcheckout.mapper;

import com.revocart.pricingcheckout.dto.response.CartItemResponse;

import jakarta.persistence.Tuple;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public final class CartMapper {

    private CartMapper() {
    }

    public static CartItemResponse mapCartItem(Tuple t) {
        BigDecimal unitPrice = t.get("unit_price", BigDecimal.class);
        int quantity = ((Number) t.get("quantity")).intValue();
        return new CartItemResponse(
                t.get("id", UUID.class),
                t.get("product_id", UUID.class),
                t.get("sku", String.class),
                t.get("name", String.class),
                t.get("brand", String.class),
                t.get("image_url", String.class),
                t.get("product_type", String.class),
                unitPrice,
                t.get("currency", String.class),
                quantity,
                unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP)
        );
    }
}