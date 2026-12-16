package com.revocart.supportnotification.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record ReturnItemResponse(UUID id, UUID orderItemId, UUID productId, UUID categoryId, int quantity,
                                 int orderQuantity, BigDecimal lineTotal, UUID policyId, int policyVersion,
                                 String inspectionResult, String inspectionNote, BigDecimal refundAmount) {
}
