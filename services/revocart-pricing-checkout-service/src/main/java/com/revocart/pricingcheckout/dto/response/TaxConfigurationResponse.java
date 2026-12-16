package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TaxConfigurationResponse(UUID id, UUID categoryId, UUID productId, String hsnSac,
                                       BigDecimal gstRate, boolean active, Instant createdAt, Instant updatedAt) {
}
