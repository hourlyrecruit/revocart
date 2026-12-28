package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to save an admin notification recipient.")
public record AdminRecipientRequest(
        @Schema(description = "Event category key, such as SUPPORT_REPLY.")
        String eventCategory,
        @Schema(description = "Email address for notifications. At least one of email or mobile is required.")
        String email,
        @Schema(description = "Mobile number for SMS notifications. At least one of email or mobile is required.")
        String mobile) {
}
