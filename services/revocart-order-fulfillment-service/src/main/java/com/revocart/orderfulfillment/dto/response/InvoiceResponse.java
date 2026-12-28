package com.revocart.orderfulfillment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Invoice details.")
public record InvoiceResponse(
        @Schema(description = "Invoice ID.") UUID id,
        @Schema(description = "Invoice number.") String invoiceNumber,
        @Schema(description = "Order ID.") UUID orderId,
        @Schema(description = "Order number.") String orderNumber,
        @Schema(description = "Buyer user ID.") UUID userId,
        @Schema(description = "Invoice date.") LocalDate invoiceDate,
        @Schema(description = "Invoice status.") String status,
        @Schema(description = "Seller legal business name.") String legalBusinessName,
        @Schema(description = "Seller business address.") String businessAddress,
        @Schema(description = "Seller GSTIN.") String gstin,
        @Schema(description = "Seller state.") String sellerState,
        @Schema(description = "Buyer name.") String buyerName,
        @Schema(description = "Buyer phone number.") String buyerPhone,
        @Schema(description = "Delivery address line 1.") String deliveryLine1,
        @Schema(description = "Delivery address line 2.") String deliveryLine2,
        @Schema(description = "Delivery city.") String deliveryCity,
        @Schema(description = "Delivery state.") String deliveryState,
        @Schema(description = "Delivery postal code.") String deliveryPincode,
        @Schema(description = "Invoice subtotal.") BigDecimal subtotal,
        @Schema(description = "Discount amount.") BigDecimal discountAmount,
        @Schema(description = "Taxable value.") BigDecimal taxableValue,
        @Schema(description = "CGST amount.") BigDecimal cgstAmount,
        @Schema(description = "SGST amount.") BigDecimal sgstAmount,
        @Schema(description = "IGST amount.") BigDecimal igstAmount,
        @Schema(description = "Shipping fee.") BigDecimal shippingFee,
        @Schema(description = "Final payable amount.") BigDecimal finalPayable,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "User ID that issued the invoice.") UUID issuedBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Cancellation time, if cancelled.") Instant cancelledAt,
        @Schema(description = "Cancellation reason, if cancelled.") String cancellationReason,
        @Schema(description = "Invoice line items.") List<Map<String, Object>> items) {
}
