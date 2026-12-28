package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Supplier payment details.")
public record SupplierPaymentResponse(
        @Schema(description = "Supplier payment ID.") UUID id,
        @Schema(description = "Payment reference.") String paymentReference,
        @Schema(description = "Supplier ID.") UUID supplierId,
        @Schema(description = "Purchase order ID.") UUID purchaseOrderId,
        @Schema(description = "Payment amount.") BigDecimal amount,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Payment method.") String method,
        @Schema(description = "Provider reference.") String providerReference,
        @Schema(description = "Payment status.") String status,
        @Schema(description = "Payment time.") Instant paidAt,
        @Schema(description = "User ID that reconciled the payment.") UUID reconciledBy,
        @Schema(description = "Reconciliation time.") Instant reconciledAt,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Creation time.") Instant createdAt) {
}
