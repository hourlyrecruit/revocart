package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to save a notification preference.")
public record PreferenceRequest(
        @Schema(description = "Event category key.")
        String eventCategory,
        @Schema(description = "Delivery channel: EMAIL, SMS or IN_APP.")
        String channel,
        @Schema(description = "True to enable this channel for the category.")
        Boolean enabled) {
}
