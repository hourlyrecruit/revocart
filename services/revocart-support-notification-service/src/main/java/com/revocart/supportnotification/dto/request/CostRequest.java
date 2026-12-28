package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request to record the cost of a warranty claim.")
public record CostRequest(
        @Schema(description = "Warranty cost amount. Must be zero or greater.")
        BigDecimal costAmount,
        @Schema(description = "Optional notes for the cost.")
        String costNotes) {
}
