package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a campaign.")
public record CampaignRequest(
        @Schema(description = "Campaign name.") String name,
        @Schema(description = "Campaign description.") String description,
        @Schema(description = "Optional start time in ISO-8601 format.") String startsAt,
        @Schema(description = "Optional end time in ISO-8601 format.") String endsAt) {
}
