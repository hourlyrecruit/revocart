package com.revocart.pricingcheckout.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record TaxConfigurationRequest(UUID categoryId, UUID productId, String hsnSac, BigDecimal gstRate) {
}
