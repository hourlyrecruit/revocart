package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Notification preference.")
public record PreferenceResponse(
        @Schema(description = "Preference ID.")
        UUID id,
        @Schema(description = "User ID that owns the preference.")
        UUID principalId,
        @Schema(description = "Preference owner type, such as BUYER or ADMIN.")
        String principalType,
        @Schema(description = "Event category key.")
        String eventCategory,
        @Schema(description = "Delivery channel: EMAIL, SMS or IN_APP.")
        String channel,
        @Schema(description = "True when this channel is enabled for the category.")
        boolean enabled,
        @Schema(description = "Last update time.")
        Instant updatedAt) {
}
