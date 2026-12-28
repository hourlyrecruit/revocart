package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Campaign details.")
public record CampaignResponse(
        @Schema(description = "Campaign ID.") UUID id,
        @Schema(description = "Campaign name.") String name,
        @Schema(description = "Campaign description.") String description,
        @Schema(description = "Start time, if set.") Instant startsAt,
        @Schema(description = "End time, if set.") Instant endsAt,
        @Schema(description = "True when the campaign is active.") boolean active,
        @Schema(description = "User ID that created the campaign.") UUID createdBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
