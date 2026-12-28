package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Request to record a supplier payment.")
public record SupplierPaymentRequest(
        @Schema(description = "Supplier ID.") UUID supplierId,
        @Schema(description = "Purchase order ID.") UUID purchaseOrderId,
        @Schema(description = "Payment amount.") BigDecimal amount,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Payment method.") String method,
        @Schema(description = "Provider reference.") String providerReference,
        @Schema(description = "Payment time.") Instant paidAt,
        @Schema(description = "Optional notes.") String notes) {
}
