package com.revocart.reporting.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

@Schema(description = "Analytics overview with all report sections.")
public record Overview(
        @Schema(description = "Time when the overview was generated.")
        Instant generatedAt,
        @Schema(description = "True if one or more sections are unavailable.")
        boolean degraded,
        @Schema(description = "Analytics sections keyed by section name.")
        Map<String, Section> sections) {
}
