package com.revocart.orderfulfillment.dto.request;

import java.math.BigDecimal;

public record NoteRequest(BigDecimal amount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                          BigDecimal igstAmount, String reason) {
}
