package com.revocart.supportnotification.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record PolicyRequest(UUID categoryId, String effectiveFrom, String effectiveTo, Integer warrantyMonths,
                            String policyText) {
}
