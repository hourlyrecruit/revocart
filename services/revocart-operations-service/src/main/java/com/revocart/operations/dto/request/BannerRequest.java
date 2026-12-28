package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to create or update a banner.")
public record BannerRequest(
        @Schema(description = "Banner title.") String title,
        @Schema(description = "Banner image media ID.") UUID imageMediaId,
        @Schema(description = "Optional target URL.") String targetUrl,
        @Schema(description = "Optional start time in ISO-8601 format.") String startsAt,
        @Schema(description = "Optional end time in ISO-8601 format.") String endsAt,
        @Schema(description = "Display order.") Integer displayOrder) {
}
