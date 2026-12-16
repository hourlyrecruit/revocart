package com.revocart.orderfulfillment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record InvoiceResponse(UUID id, String invoiceNumber, UUID orderId, String orderNumber, UUID userId,
                              LocalDate invoiceDate, String status, String legalBusinessName,
                              String businessAddress, String gstin, String sellerState, String buyerName,
                              String buyerPhone, String deliveryLine1, String deliveryLine2,
                              String deliveryCity, String deliveryState, String deliveryPincode,
                              BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxableValue,
                              BigDecimal cgstAmount, BigDecimal sgstAmount, BigDecimal igstAmount,
                              BigDecimal shippingFee, BigDecimal finalPayable, String currency,
                              UUID issuedBy, Instant createdAt, Instant cancelledAt,
                              String cancellationReason, List<Map<String, Object>> items) {
}
