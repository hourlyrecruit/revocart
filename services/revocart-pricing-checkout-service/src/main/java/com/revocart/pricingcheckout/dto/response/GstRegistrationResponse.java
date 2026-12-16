package com.revocart.pricingcheckout.dto.response;

import java.time.Instant;
import java.util.UUID;

public record GstRegistrationResponse(UUID id, String legalBusinessName, String businessAddress, String gstin,
                                      String state, String stateCode, String invoiceSeriesPrefix, Instant updatedAt) {
}
