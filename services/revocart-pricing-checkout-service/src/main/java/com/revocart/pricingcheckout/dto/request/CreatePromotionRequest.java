package com.revocart.pricingcheckout.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreatePromotionRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull PromotionType type,
        @NotNull DiscountType discountType,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 10, fraction = 2) BigDecimal discountValue,
        @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9_-]*") String code,
        UUID productId,
        @Positive Integer maxTotalUses,
        @Positive Integer maxUsesPerBuyer,
        @NotNull Instant startsAt,
        Instant endsAt
) {
    public enum PromotionType { CAMPAIGN, COUPON }
    public enum DiscountType { PERCENTAGE, FIXED }
}
