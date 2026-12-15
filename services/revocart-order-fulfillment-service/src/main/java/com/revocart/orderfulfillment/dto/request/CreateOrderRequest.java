package com.revocart.orderfulfillment.dto.request;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(
    @NotNull UUID buyerId,
    @NotNull UUID checkoutId,
    UUID inventoryReservationId,
    @NotEmpty @Size(max=500) List<@Valid OrderItemRequest> items,
    @NotNull @DecimalMin("0.00") BigDecimal subtotal,
    @NotNull @DecimalMin("0.00") BigDecimal discountTotal,
    @NotNull @DecimalMin("0.00") BigDecimal taxTotal,
    @NotNull @DecimalMin("0.00") BigDecimal shippingFee,
    @NotNull @DecimalMin("0.01") BigDecimal grandTotal,
    @NotBlank @Size(min=3,max=3) String currency,
    @NotNull @Valid AddressSnapshotRequest shippingAddress
) {}
