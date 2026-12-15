package com.revocart.orderfulfillment.dto.request;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemRequest(
    UUID productId,
    @Size(max=100) String sku,
    @NotBlank @Size(max=500) String titleSnapshot,
    @Pattern(regexp="NEW|REFURBISHED") String productType,
    @Size(max=32) String refurbishmentGrade,
    @Min(1) @Max(999) int quantity,
    @NotNull @DecimalMin("0.01") BigDecimal unitPrice,
    @NotNull @DecimalMin("0.00") BigDecimal discountAmount,
    @NotNull @DecimalMin("0.00") BigDecimal lineTotal
) {}
