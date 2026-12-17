package com.revocart.operations.dto.request;

import java.math.BigDecimal;

public record OfferRequest(BigDecimal amount, String notes) {
    }
