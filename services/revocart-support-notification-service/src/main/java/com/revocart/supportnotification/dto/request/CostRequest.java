package com.revocart.supportnotification.dto.request;

import java.math.BigDecimal;

public record CostRequest(BigDecimal costAmount, String costNotes) {
}
