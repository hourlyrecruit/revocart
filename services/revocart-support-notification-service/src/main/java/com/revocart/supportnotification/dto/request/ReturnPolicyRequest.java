package com.revocart.supportnotification.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record ReturnPolicyRequest(UUID categoryId, String effectiveFrom, String effectiveTo,
                                  Integer returnWindowDays, Boolean fullRefundAllowed,
                                  Boolean partialRefundAllowed, BigDecimal restockingFeePercent,
                                  String policyText) {
}
