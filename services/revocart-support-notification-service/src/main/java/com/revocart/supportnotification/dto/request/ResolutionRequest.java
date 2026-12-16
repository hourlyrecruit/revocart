package com.revocart.supportnotification.dto.request;

import java.math.BigDecimal;

public record ResolutionRequest(String resolution, String resolutionNotes, Boolean additionalChargeRequired,
                                BigDecimal additionalChargeAmount, BigDecimal refundAmount) {
}
