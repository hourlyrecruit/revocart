package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Banner details.")
public record BannerResponse(
        @Schema(description = "Banner ID.") UUID id,
        @Schema(description = "Banner title.") String title,
        @Schema(description = "Banner image media ID.") UUID imageMediaId,
        @Schema(description = "Banner image URL.") String imageUrl,
        @Schema(description = "Optional target URL.") String targetUrl,
        @Schema(description = "Start time, if set.") Instant startsAt,
        @Schema(description = "End time, if set.") Instant endsAt,
        @Schema(description = "Display order.") int displayOrder,
        @Schema(description = "True when the banner is active.") boolean active,
        @Schema(description = "User ID that created the banner.") UUID createdBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
