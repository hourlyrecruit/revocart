package com.revocart.orderfulfillment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request with a note and optional tax amounts.")
public record NoteRequest(
        @Schema(description = "Amount.") BigDecimal amount,
        @Schema(description = "CGST amount.") BigDecimal cgstAmount,
        @Schema(description = "SGST amount.") BigDecimal sgstAmount,
        @Schema(description = "IGST amount.") BigDecimal igstAmount,
        @Schema(description = "Reason or note.") String reason) {
}
